package com.atguigu.java.ai.langchain4j.service;

import com.atguigu.java.ai.langchain4j.entity.DoctorSchedule;
import com.baomidou.mybatisplus.spring.service.IService;

public interface DoctorScheduleService extends IService<DoctorSchedule> {

    /**
     * 查询某科室在指定日期、时段是否有剩余号源（可指定医生）。
     */
    boolean hasAvailable(String department, String date, String time, String doctorName);
}
