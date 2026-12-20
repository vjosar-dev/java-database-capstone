package com.project.back_end.services;

import com.project.back_end.DTO.AppointmentDTO;
import com.project.back_end.models.Appointment;
import com.project.back_end.models.Doctor;
import com.project.back_end.models.Patient;
import com.project.back_end.repo.AppointmentRepository;
import com.project.back_end.repo.PatientRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

// 1. Service-layer class. Written in full because this package also has a
//    class called `Service`, and a short @Service would clash with it.
@org.springframework.stereotype.Service
public class PatientService {

    private static final Logger logger = LoggerFactory.getLogger(PatientService.class);

    private final PatientRepository patientRepository;
    private final AppointmentRepository appointmentRepository;
    private final TokenService tokenService;

    // 2. Constructor injection of dependencies
    public PatientService(PatientRepository patientRepository,
                          AppointmentRepository appointmentRepository,
                          TokenService tokenService) {
        this.patientRepository = patientRepository;
        this.appointmentRepository = appointmentRepository;
        this.tokenService = tokenService;
    }

    // 3. Save a new patient: 1 = success, 0 = error.
    @Transactional
    public int createPatient(Patient patient) {
        try {
            patientRepository.save(patient);
            return 1;
        } catch (Exception e) {
            logger.error("Error creating patient", e);
            return 0;
        }
    }

    // 4. A patient's appointments. The ID must belong to the patient in the token.
    @Transactional
    public ResponseEntity<Map<String, Object>> getPatientAppointment(Long id, String token) {
        Map<String, Object> response = new HashMap<>();

        try {
            String email = tokenService.extractIdentifier(token);
            Patient patient = patientRepository.findByEmail(email);

            if (patient == null || !patient.getId().equals(id)) {
                response.put("message", "Unauthorized: you can only view your own appointments");
                return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(response);
            }

            List<Appointment> appointments = appointmentRepository.findByPatientId(id);
            response.put("appointments", toDTOs(appointments));
            return ResponseEntity.ok(response);

        } catch (Exception e) {
            logger.error("Error fetching patient appointments", e);
            response.put("message", "Error fetching appointments");
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(response);
        }
    }

    // 5. Filter a patient's appointments by "past" (status 1) or "future" (status 0).
    @Transactional
    public ResponseEntity<Map<String, Object>> filterByCondition(String condition, Long id) {
        Map<String, Object> response = new HashMap<>();

        Integer status = statusFor(condition);
        if (status == null) {
            response.put("message", "Invalid condition. Use 'past' or 'future'");
            return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(response);
        }

        try {
            List<Appointment> appointments =
                    appointmentRepository.findByPatient_IdAndStatusOrderByAppointmentTimeAsc(id, status);
            response.put("appointments", toDTOs(appointments));
            return ResponseEntity.ok(response);

        } catch (Exception e) {
            logger.error("Error filtering appointments by condition", e);
            response.put("message", "Error filtering appointments");
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(response);
        }
    }

    // 6. Filter a patient's appointments by doctor name.
    @Transactional
    public ResponseEntity<Map<String, Object>> filterByDoctor(String name, Long patientId) {
        Map<String, Object> response = new HashMap<>();

        try {
            List<Appointment> appointments =
                    appointmentRepository.filterByDoctorNameAndPatientId(name, patientId);
            response.put("appointments", toDTOs(appointments));
            return ResponseEntity.ok(response);

        } catch (Exception e) {
            logger.error("Error filtering appointments by doctor", e);
            response.put("message", "Error filtering appointments");
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(response);
        }
    }

    // 7. Filter a patient's appointments by doctor name and "past"/"future".
    @Transactional
    public ResponseEntity<Map<String, Object>> filterByDoctorAndCondition(String condition, String name, long patientId) {
        Map<String, Object> response = new HashMap<>();

        Integer status = statusFor(condition);
        if (status == null) {
            response.put("message", "Invalid condition. Use 'past' or 'future'");
            return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(response);
        }

        try {
            List<Appointment> appointments =
                    appointmentRepository.filterByDoctorNameAndPatientIdAndStatus(name, patientId, status);
            response.put("appointments", toDTOs(appointments));
            return ResponseEntity.ok(response);

        } catch (Exception e) {
            logger.error("Error filtering appointments by doctor and condition", e);
            response.put("message", "Error filtering appointments");
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(response);
        }
    }

    // 8. The logged-in patient's details, found from the email in the token.
    public ResponseEntity<Map<String, Object>> getPatientDetails(String token) {
        Map<String, Object> response = new HashMap<>();

        try {
            String email = tokenService.extractIdentifier(token);
            Patient patient = patientRepository.findByEmail(email);

            if (patient == null) {
                response.put("message", "Patient not found");
                return ResponseEntity.status(HttpStatus.NOT_FOUND).body(response);
            }

            response.put("patient", patient);
            return ResponseEntity.ok(response);

        } catch (Exception e) {
            logger.error("Error fetching patient details", e);
            response.put("message", "Error fetching patient details");
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(response);
        }
    }

    // "past" -> 1, "future" -> 0, anything else -> null (invalid).
    private Integer statusFor(String condition) {
        if (condition == null) {
            return null;
        }
        switch (condition.trim().toLowerCase()) {
            case "past":
                return 1;
            case "future":
                return 0;
            default:
                return null;
        }
    }

    // 10. Converts entities to AppointmentDTOs so only the needed fields are sent.
    private List<AppointmentDTO> toDTOs(List<Appointment> appointments) {
        List<AppointmentDTO> dtos = new ArrayList<>();
        for (Appointment a : appointments) {
            Doctor d = a.getDoctor();
            Patient p = a.getPatient();
            dtos.add(new AppointmentDTO(
                    a.getId(),
                    d != null ? d.getId() : null,
                    d != null ? d.getName() : null,
                    p != null ? p.getId() : null,
                    p != null ? p.getName() : null,
                    p != null ? p.getEmail() : null,
                    p != null ? p.getPhone() : null,
                    p != null ? p.getAddress() : null,
                    a.getAppointmentTime(),
                    a.getStatus()
            ));
        }
        return dtos;
    }
}