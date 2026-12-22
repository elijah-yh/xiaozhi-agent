package com.atguigu.java.ai.langchain4j.tools;

import com.atguigu.java.ai.langchain4j.entity.Appointment;
import com.atguigu.java.ai.langchain4j.service.AppointmentService;
import com.atguigu.java.ai.langchain4j.service.DoctorScheduleService;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

@Component
public class AppointmentTools {

    @Autowired
    private AppointmentService appointmentService;

    @Autowired
    private DoctorScheduleService doctorScheduleService;

    @Tool(description = "根据参数，先执行工具方法queryDepartment查询是否可预约，并直接给用户回答是否可预约，并让用户确认所有预约信息，用户确认后再进行预约。如果用户没有提供具体的医生姓名，请从向量存储中找到一位医生。")
    public String bookAppointment(Appointment appointment) {
        return appointmentService.book(appointment);
    }

    @Tool(description = "根据参数，查询预约是否存在，如果存在则删除预约记录并返回取消预约成功，否则返回取消预约失败")
    public String cancelAppointment(Appointment appointment) {
        return appointmentService.cancel(appointment);
    }

    @Tool(description = "根据科室名称，日期，时间和医生查询是否有号源，并返回给用户")
    public boolean queryDepartment(
            @ToolParam(description = "科室名称") String name,
            @ToolParam(description = "日期") String date,
            @ToolParam(description = "时间，可选值：上午、下午") String time,
            @ToolParam(description = "医生名称", required = false) String doctorName
    ) {
        // 查号源：指定医生查该医生，未指定查该科室任意医生；剩余号源 > 0 才算可约
        return doctorScheduleService.hasAvailable(name, date, time, doctorName);
    }
}
