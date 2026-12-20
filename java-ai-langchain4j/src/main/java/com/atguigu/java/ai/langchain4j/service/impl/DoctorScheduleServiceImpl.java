package com.atguigu.java.ai.langchain4j.service.impl;

import com.atguigu.java.ai.langchain4j.entity.DoctorSchedule;
import com.atguigu.java.ai.langchain4j.mapper.DoctorScheduleMapper;
import com.atguigu.java.ai.langchain4j.service.DoctorScheduleService;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.spring.service.impl.ServiceImpl;
import org.springframework.stereotype.Service;

@Service
public class DoctorScheduleServiceImpl extends ServiceImpl<DoctorScheduleMapper, DoctorSchedule>
        implements DoctorScheduleService {

    /**
     * 查询某科室在指定日期、时段是否有剩余号源（可指定医生）。
     */
    @Override
    public boolean hasAvailable(String department, String date, String time, String doctorName) {
        // 1. 按科室、日期、时段 + 剩余号源大于 0 组装查询
        LambdaQueryWrapper<DoctorSchedule> queryWrapper = new LambdaQueryWrapper<>();
        queryWrapper.eq(DoctorSchedule::getDepartment, department);
        queryWrapper.eq(DoctorSchedule::getDate, date);
        queryWrapper.eq(DoctorSchedule::getTime, time);
        queryWrapper.gt(DoctorSchedule::getRemaining, 0);
        // 2. 指定医生时再加医生条件，未指定则查该科室所有医生
        if (doctorName != null && !doctorName.isEmpty()) {
            queryWrapper.eq(DoctorSchedule::getDoctorName, doctorName);
        }
        // 3. 只要存在剩余号源，就说明可预约
        return baseMapper.selectCount(queryWrapper) > 0;
    }
}
