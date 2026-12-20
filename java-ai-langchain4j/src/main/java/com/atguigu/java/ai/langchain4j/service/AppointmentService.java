package com.atguigu.java.ai.langchain4j.service;

import com.atguigu.java.ai.langchain4j.entity.Appointment;
import com.baomidou.mybatisplus.spring.service.IService;

public interface AppointmentService extends IService<Appointment> {
    Appointment getOne(Appointment appointment);

    /**
     * 挂号：查重 → 条件扣减号源 → 写预约（事务），返回结果提示。
     */
    String book(Appointment appointment);

    /**
     * 取消挂号：删除预约 + 回补号源（事务），无记录返回失败提示。
     */
    String cancel(Appointment appointment);
}
