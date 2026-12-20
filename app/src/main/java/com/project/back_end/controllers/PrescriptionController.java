package com.project.back_end.controllers;

import com.project.back_end.models.Prescription;
import com.project.back_end.services.AppointmentService;
import com.project.back_end.services.PrescriptionService;
import com.project.back_end.services.Service;
import jakarta.validation.Valid;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.HashMap;
import java.util.Map;

// 1. REST controller; all routes start with ${api.path}prescription (e.g. /prescription)
@RestController
@RequestMapping("${api.path}" + "prescription")
public class PrescriptionController {

    private static final int STATUS_COMPLETED = 1;

    private final PrescriptionService prescriptionService;
    private final Service service;
    private final AppointmentService appointmentService;

    // 2. Constructor injection of PrescriptionService, the shared Service and AppointmentService
    @Autowired
    public PrescriptionController(PrescriptionService prescriptionService,
                                  Service service,
                                  AppointmentService appointmentService) {
        this.prescriptionService = prescriptionService;
        this.service = service;
        this.appointmentService = appointmentService;
    }

    // 3. POST /prescription/{token}  (doctor only)
    //    Save a prescription, then mark its appointment as completed (status 1).
    @PostMapping("/{token}")
    public ResponseEntity<Map<String, String>> savePrescription(@PathVariable String token,
                                                                @Valid @RequestBody Prescription prescription) {
        ResponseEntity<Map<String, String>> tokenCheck = service.validateToken(token, "doctor");
        if (isInvalid(tokenCheck)) {
            return tokenCheck;
        }

        ResponseEntity<Map<String, String>> result = prescriptionService.savePrescription(prescription);

        // Only update the appointment if the prescription was actually created
        if (result.getStatusCode().equals(HttpStatus.CREATED) && prescription.getAppointmentId() != null) {
            appointmentService.changeStatus(prescription.getAppointmentId(), STATUS_COMPLETED);
        }
        return result;
    }

    // 4. GET /prescription/{appointmentId}/{token}  (doctor only)
    //    {"prescription": [...]}; the list is empty (with a message) if none exists.
    @GetMapping("/{appointmentId}/{token}")
    public ResponseEntity<Map<String, Object>> getPrescription(@PathVariable Long appointmentId,
                                                               @PathVariable String token) {
        ResponseEntity<Map<String, String>> tokenCheck = service.validateToken(token, "doctor");
        if (isInvalid(tokenCheck)) {
            return ResponseEntity.status(tokenCheck.getStatusCode())
                    .body(new HashMap<String, Object>(tokenCheck.getBody()));
        }
        return prescriptionService.getPrescription(appointmentId);
    }

    // Service.validateToken returns an empty body when the token is valid.
    private boolean isInvalid(ResponseEntity<Map<String, String>> tokenCheck) {
        Map<String, String> body = tokenCheck.getBody();
        return body != null && !body.isEmpty();
    }
}