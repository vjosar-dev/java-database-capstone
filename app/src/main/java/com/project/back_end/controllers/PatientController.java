package com.project.back_end.controllers;

import com.project.back_end.DTO.Login;
import com.project.back_end.models.Patient;
import com.project.back_end.services.PatientService;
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

// 1. REST controller; all routes start with /patient
@RestController
@RequestMapping("/patient")
public class PatientController {

    private final PatientService patientService;
    private final Service service;

    // 2. Constructor injection of PatientService and the shared Service
    @Autowired
    public PatientController(PatientService patientService, Service service) {
        this.patientService = patientService;
        this.service = service;
    }

    // 3. GET /patient/{token}  ->  {"patient": {...}}  (patient only)
    @GetMapping("/{token}")
    public ResponseEntity<Map<String, Object>> getPatient(@PathVariable String token) {
        ResponseEntity<Map<String, String>> tokenCheck = service.validateToken(token, "patient");
        if (isInvalid(tokenCheck)) {
            return toObjectResponse(tokenCheck);
        }
        return patientService.getPatientDetails(token);
    }

    // 4. POST /patient  - sign up a new patient
    @PostMapping
    public ResponseEntity<Map<String, String>> createPatient(@Valid @RequestBody Patient patient) {
        Map<String, String> response = new HashMap<>();

        if (!service.validatePatient(patient)) {
            response.put("message", "Patient with email id or phone no already exist");
            return ResponseEntity.status(HttpStatus.CONFLICT).body(response);
        }

        if (patientService.createPatient(patient) == 1) {
            response.put("message", "Signup successful");
            return ResponseEntity.status(HttpStatus.CREATED).body(response);
        }

        response.put("message", "Internal server error");
        return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(response);
    }

    // 5. POST /patient/login  ->  {"token": ...} on success
    @PostMapping("/login")
    public ResponseEntity<Map<String, String>> login(@RequestBody Login login) {
        return service.validatePatientLogin(login);
    }

    // 6. GET /patient/{id}/{token}  ->  {"appointments": [...]}  (patient only)
    @GetMapping("/{id}/{token}")
    public ResponseEntity<Map<String, Object>> getPatientAppointment(@PathVariable Long id,
                                                                     @PathVariable String token) {
        ResponseEntity<Map<String, String>> tokenCheck = service.validateToken(token, "patient");
        if (isInvalid(tokenCheck)) {
            return toObjectResponse(tokenCheck);
        }
        return patientService.getPatientAppointment(id, token);
    }

    // 7. GET /patient/filter/{condition}/{name}/{token}  (patient only)
    //    condition = "past" or "future"; use "null" for a filter that isn't set.
    @GetMapping("/filter/{condition}/{name}/{token}")
    public ResponseEntity<Map<String, Object>> filterPatientAppointment(@PathVariable String condition,
                                                                        @PathVariable String name,
                                                                        @PathVariable String token) {
        ResponseEntity<Map<String, String>> tokenCheck = service.validateToken(token, "patient");
        if (isInvalid(tokenCheck)) {
            return toObjectResponse(tokenCheck);
        }
        return service.filterPatient(condition, name, token);
    }

    // Service.validateToken returns an empty body when the token is valid.
    private boolean isInvalid(ResponseEntity<Map<String, String>> tokenCheck) {
        Map<String, String> body = tokenCheck.getBody();
        return body != null && !body.isEmpty();
    }

    // Re-wraps a token error so it fits methods that return Map<String, Object>.
    private ResponseEntity<Map<String, Object>> toObjectResponse(ResponseEntity<Map<String, String>> tokenCheck) {
        return ResponseEntity.status(tokenCheck.getStatusCode())
                .body(new HashMap<String, Object>(tokenCheck.getBody()));
    }
}