package com.carrental.appointment.controller;

import com.carrental.appointment.service.AppointmentService;
import com.carrental.common.R;
import com.carrental.security.UserContext;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/appointments")
public class AppointmentController {

    private final AppointmentService appointmentService;

    public AppointmentController(AppointmentService appointmentService) {
        this.appointmentService = appointmentService;
    }

    public record CreateReq(@NotNull Long carId, Long storeId,
                            @NotNull @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime appointTime,
                            Integer type, String remark) {
    }

    @PostMapping
    public R<Map<String, Object>> create(@Valid @RequestBody CreateReq req) {
        return R.ok(appointmentService.create(UserContext.currentId(), req.carId(), req.storeId(),
                req.appointTime(), req.type(), req.remark()));
    }

    @GetMapping("/my")
    public R<List<Map<String, Object>>> my() {
        return R.ok(appointmentService.listMine(UserContext.currentId()));
    }

    @PutMapping("/{id}/cancel")
    public R<Void> cancel(@PathVariable Long id) {
        appointmentService.cancel(UserContext.currentId(), id);
        return R.ok();
    }
}
