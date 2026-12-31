package com.atguigu.java.ai.langchain4j.service.impl;

import com.atguigu.java.ai.langchain4j.entity.Appointment;
import com.atguigu.java.ai.langchain4j.entity.DoctorSchedule;
import com.atguigu.java.ai.langchain4j.mapper.AppointmentMapper;
import com.atguigu.java.ai.langchain4j.mapper.DoctorScheduleMapper;
import com.atguigu.java.ai.langchain4j.service.AppointmentService;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.UpdateWrapper;
import com.baomidou.mybatisplus.spring.service.impl.ServiceImpl;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.interceptor.TransactionAspectSupport;

@Service
public class AppointmentServiceImpl extends ServiceImpl<AppointmentMapper, Appointment>
        implements AppointmentService {

    @Autowired
    private DoctorScheduleMapper doctorScheduleMapper;

    /**
     * 查询订单是否存在
     *
     * @param appointment 预约信息
     * @return 预约记录（不存在则返回 null）
     */
    @Override
    public Appointment getOne(Appointment appointment) {
        LambdaQueryWrapper<Appointment> queryWrapper = new LambdaQueryWrapper<>();
        // 防重维度：同一身份证 + 同一科室 + 同一日期时段只允许一条预约
        queryWrapper.eq(Appointment::getIdCard, appointment.getIdCard());
        queryWrapper.eq(Appointment::getDepartment, appointment.getDepartment());
        queryWrapper.eq(Appointment::getDate, appointment.getDate());
        queryWrapper.eq(Appointment::getTime, appointment.getTime());

        return baseMapper.selectOne(queryWrapper);
    }

    /**
     * 挂号主流程：查重 → 条件扣号 → 写预约，全程一个事务。
     */
    @Transactional
    @Override
    public String book(Appointment appointment) {
        // 1. 重复预约校验：同一人同一科室同一时段已约过则直接拒绝
        if (getOne(appointment) != null) {
            return "您在相同的科室和时间已有预约";
        }
        // 2. 条件扣减号源：remaining - 1（WHERE remaining > 0），扣不动即满号
        if (!deductSchedule(appointment)) {
            return "该时段号源已约满，请换其他时间或医生";
        }
        // 3. 扣号成功再写预约；写入失败会与扣号一起回滚
        appointment.setId(null);
        try {
            save(appointment);
        } catch (DuplicateKeyException e) {
            // 并发时两个请求可能都过了第 1 步查重，由唯一索引兜底：标记回滚，把刚扣的号源退回去
            TransactionAspectSupport.currentTransactionStatus().setRollbackOnly();
            return "您在相同的科室和时间已有预约";
        }
        return "预约成功，并返回预约详情";
    }

    /**
     * 取消挂号主流程：删预约 → 回补号源，全程一个事务；无记录直接返回失败提示。
     */
    @Transactional
    @Override
    public String cancel(Appointment appointment) {
        // 1. 查预约记录，没有则返回失败提示
        Appointment appointmentDB = getOne(appointment);
        if (appointmentDB == null) {
            return "您没有预约记录，请核对预约科室和时间";
        }
        // 2. 删除预约记录
        removeById(appointmentDB.getId());
        // 3. 回补号源：该预约对应的医生排班 remaining + 1
        restoreSchedule(appointmentDB);
        return "取消预约成功";
    }

    /**
     * 扣减号源：未指定医生时先选一位还有号的医生记进预约，再对该医生 remaining 减一。
     */
    private boolean deductSchedule(Appointment appointment) {
        // 未指定医生：自动选一位还有号的医生，写进预约，保证取消时能回补到人
        if (appointment.getDoctorName() == null || appointment.getDoctorName().isEmpty()) {
            DoctorSchedule schedule = pickAvailable(appointment);
            if (schedule == null) {
                return false;
            }
            appointment.setDoctorName(schedule.getDoctorName());
        }
        UpdateWrapper<DoctorSchedule> wrapper = new UpdateWrapper<>();
        wrapper.setSql("remaining = remaining - 1");
        wrapper.eq("department", appointment.getDepartment());
        wrapper.eq("date", appointment.getDate());
        wrapper.eq("time", appointment.getTime());
        wrapper.eq("doctor_name", appointment.getDoctorName());
        wrapper.gt("remaining", 0);
        return doctorScheduleMapper.update(null, wrapper) > 0;
    }

    /**
     * 回补号源：按预约里记的科室、日期、时段、医生，remaining 加一。
     */
    private void restoreSchedule(Appointment appointmentDB) {
        UpdateWrapper<DoctorSchedule> wrapper = new UpdateWrapper<>();
        wrapper.setSql("remaining = remaining + 1");
        wrapper.eq("department", appointmentDB.getDepartment());
        wrapper.eq("date", appointmentDB.getDate());
        wrapper.eq("time", appointmentDB.getTime());
        wrapper.eq("doctor_name", appointmentDB.getDoctorName());
        doctorScheduleMapper.update(null, wrapper);
    }

    /**
     * 在该科室该时段挑一位还有号的医生；没有则返回 null。
     */
    private DoctorSchedule pickAvailable(Appointment appointment) {
        LambdaQueryWrapper<DoctorSchedule> queryWrapper = new LambdaQueryWrapper<>();
        queryWrapper.eq(DoctorSchedule::getDepartment, appointment.getDepartment());
        queryWrapper.eq(DoctorSchedule::getDate, appointment.getDate());
        queryWrapper.eq(DoctorSchedule::getTime, appointment.getTime());
        queryWrapper.gt(DoctorSchedule::getRemaining, 0);
        queryWrapper.last("LIMIT 1");
        return doctorScheduleMapper.selectOne(queryWrapper);
    }
}
