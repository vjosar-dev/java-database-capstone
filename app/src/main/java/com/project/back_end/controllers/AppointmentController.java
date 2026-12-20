package com.project.back_end.controllers;

import com.project.back_end.models.Appointment;
import com.project.back_end.services.AppointmentService;
import com.project.back_end.services.Service;
import jakarta.validation.Valid;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.util.HashMap;
import java.util.Map;

// 1. REST controller; all routes start with /appointments
@RestController
@RequestMapping("/appointments")
public class AppointmentController {

    private final AppointmentService appointmentService;
    private final Service service;

    // 2. Constructor injection of the appointment service and the shared Service
    @Autowired
    public AppointmentController(AppointmentService appointmentService, Service service) {
        this.appointmentService = appointmentService;
        this.service = service;
    }

    // 3. GET /appointments/{date}/{patientName}/{token}  (doctor only)
    //    A doctor's appointments on a date, optionally filtered by patient name.
    @GetMapping("/{date}/{patientName}/{token}")
    public ResponseEntity<Map<String, Object>> getAppointments(
            @PathVariable @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
            @PathVariable String patientName,
            @PathVariable String token) {

        ResponseEntity<Map<String, String>> tokenCheck = service.validateToken(token, "doctor");
        if (isInvalid(tokenCheck)) {
            return ResponseEntity.status(tokenCheck.getStatusCode())
                    .body(new HashMap<String, Object>(tokenCheck.getBody()));
        }

        return ResponseEntity.ok(appointmentService.getAppointment(patientName, date, token));
    }

    // 4. POST /appointments/{token}  (patient only)
    //    Book a new appointment after checking the doctor and time slot.
    @PostMapping("/{token}")
    public ResponseEntity<Map<String, String>> bookAppointment(@Valid @RequestBody Appointment appointment,
                                                               @PathVariable String token) {
        ResponseEntity<Map<String, String>> tokenCheck = service.validateToken(token, "patient");
        if (isInvalid(tokenCheck)) {
            return tokenCheck;
        }

        Map<String, String> response = new HashMap<>();

        int validation = service.validateAppointment(appointment);
        if (validation == -1) {
            response.put("message", "Invalid doctor ID");
            return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(response);
        }
        if (validation == 0) {
            response.put("message", "Appointment already booked for the given time");
            return ResponseEntity.status(HttpStatus.CONFLICT).body(response);
        }

        if (appointmentService.bookAppointment(appointment) == 1) {
            response.put("message", "Appointment booked successfully");
            return ResponseEntity.status(HttpStatus.CREATED).body(response);
        }

        response.put("message", "Error booking appointment");
        return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(response);
    }

    // 5. PUT /appointments/{token}  (patient only)
    //    Update an existing appointment; validation happens in AppointmentService.
    @PutMapping("/{token}")
    public ResponseEntity<Map<String, String>> updateAppointment(@Valid @RequestBody Appointment appointment,
                                                                 @PathVariable String token) {
        ResponseEntity<Map<String, String>> tokenCheck = service.validateToken(token, "patient");
        if (isInvalid(tokenCheck)) {
            return tokenCheck;
        }

        return appointmentService.updateAppointment(appointment);
    }

    // 6. DELETE /appointments/{id}/{token}  (patient only)
    //    Cancel an appointment; AppointmentService checks it belongs to this patient.
    @DeleteMapping("/{id}/{token}")
    public ResponseEntity<Map<String, String>> cancelAppointment(@PathVariable long id,
                                                                 @PathVariable String token) {
        ResponseEntity<Map<String, String>> tokenCheck = service.validateToken(token, "patient");
        if (isInvalid(tokenCheck)) {
            return tokenCheck;
        }

        return appointmentService.cancelAppointment(id, token);
    }

    // Service.validateToken returns an empty body when the token is valid.
    private boolean isInvalid(ResponseEntity<Map<String, String>> tokenCheck) {
        Map<String, String> body = tokenCheck.getBody();
        return body != null && !body.isEmpty();
    }
}