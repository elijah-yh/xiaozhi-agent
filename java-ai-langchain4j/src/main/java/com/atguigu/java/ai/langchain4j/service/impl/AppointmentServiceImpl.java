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
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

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
        // 2. 条件扣减号源：remaining - 1（WHERE remaining > 0），影响行数为 0 即满号
        if (deductSchedule(appointment) == 0) {
            return "该时段号源已约满，请换其他时间或医生";
        }
        // 3. 扣号成功再写预约；写入失败会与扣号一起回滚
        appointment.setId(null);
        save(appointment);
        return "预约成功，并返回预约详情";
    }

    /**
     * 扣减号源：按科室 + 日期 + 时段定位排班，remaining 减一；指定医生扣该医生，否则扣任意有号医生。
     */
    private int deductSchedule(Appointment appointment) {
        UpdateWrapper<DoctorSchedule> wrapper = new UpdateWrapper<>();
        wrapper.setSql("remaining = remaining - 1");
        wrapper.eq("department", appointment.getDepartment());
        wrapper.eq("date", appointment.getDate());
        wrapper.eq("time", appointment.getTime());
        wrapper.gt("remaining", 0);
        if (appointment.getDoctorName() != null && !appointment.getDoctorName().isEmpty()) {
            wrapper.eq("doctor_name", appointment.getDoctorName());
        } else {
            wrapper.last("LIMIT 1");
        }
        return doctorScheduleMapper.update(null, wrapper);
    }
}
