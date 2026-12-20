package com.project.back_end.services;

import com.project.back_end.DTO.AppointmentDTO;
import com.project.back_end.models.Appointment;
import com.project.back_end.models.Doctor;
import com.project.back_end.models.Patient;
import com.project.back_end.repo.AppointmentRepository;
import com.project.back_end.repo.DoctorRepository;
import com.project.back_end.repo.PatientRepository;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

// 1. Service-layer class. The annotation is written in full because this package
//    also has a class called `Service`, and the two names would clash.
@org.springframework.stereotype.Service
public class AppointmentService {

    private final AppointmentRepository appointmentRepository;
    private final PatientRepository patientRepository;
    private final DoctorRepository doctorRepository;
    private final TokenService tokenService;
    private final Service service;

    // 2. Constructor injection of all dependencies
    public AppointmentService(AppointmentRepository appointmentRepository,
                              PatientRepository patientRepository,
                              DoctorRepository doctorRepository,
                              TokenService tokenService,
                              Service service) {
        this.appointmentRepository = appointmentRepository;
        this.patientRepository = patientRepository;
        this.doctorRepository = doctorRepository;
        this.tokenService = tokenService;
        this.service = service;
    }

    // 4. Book a new appointment: returns 1 on success, 0 on failure.
    @Transactional
    public int bookAppointment(Appointment appointment) {
        try {
            appointmentRepository.save(appointment);
            return 1;
        } catch (Exception e) {
            return 0;
        }
    }

    // 5. Update an existing appointment after validating it.
    @Transactional
    public ResponseEntity<Map<String, String>> updateAppointment(Appointment appointment) {
        Map<String, String> response = new HashMap<>();

        try {
            Optional<Appointment> existingOpt = appointmentRepository.findById(appointment.getId());
            if (existingOpt.isEmpty()) {
                response.put("message", "Appointment not found");
                return ResponseEntity.status(HttpStatus.NOT_FOUND).body(response);
            }
            Appointment existing = existingOpt.get();

            // Only the patient who booked the appointment can change it
            if (appointment.getPatient() == null
                    || existing.getPatient() == null
                    || !existing.getPatient().getId().equals(appointment.getPatient().getId())) {
                response.put("message", "Patient ID mismatch: you can only update your own appointment");
                return ResponseEntity.status(HttpStatus.FORBIDDEN).body(response);
            }

            // Only scheduled appointments (status 0) can be changed
            if (existing.getStatus() != 0) {
                response.put("message", "Only scheduled appointments can be updated");
                return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(response);
            }

            // Check the doctor exists and is free at the new time
            int validation = service.validateAppointment(appointment);
            if (validation == -1) {
                response.put("message", "Invalid doctor ID");
                return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(response);
            }
            if (validation == 0) {
                response.put("message", "Appointment already booked for the given time");
                return ResponseEntity.status(HttpStatus.CONFLICT).body(response);
            }

            Optional<Doctor> doctorOpt = doctorRepository.findById(appointment.getDoctor().getId());
            if (doctorOpt.isEmpty()) {
                response.put("message", "Invalid doctor ID");
                return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(response);
            }

            existing.setDoctor(doctorOpt.get());
            existing.setAppointmentTime(appointment.getAppointmentTime());
            appointmentRepository.save(existing);

            response.put("message", "Appointment updated successfully");
            return ResponseEntity.ok(response);

        } catch (Exception e) {
            response.put("message", "Error updating appointment: " + e.getMessage());
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(response);
        }
    }

    // 6. Cancel an appointment. Only the patient who booked it may cancel it.
    @Transactional
    public ResponseEntity<Map<String, String>> cancelAppointment(long id, String token) {
        Map<String, String> response = new HashMap<>();

        try {
            Optional<Appointment> appointmentOpt = appointmentRepository.findById(id);
            if (appointmentOpt.isEmpty()) {
                response.put("message", "Appointment not found");
                return ResponseEntity.status(HttpStatus.NOT_FOUND).body(response);
            }
            Appointment appointment = appointmentOpt.get();

            String email = tokenService.extractIdentifier(token);
            Patient patient = patientRepository.findByEmail(email);

            if (patient == null
                    || appointment.getPatient() == null
                    || !patient.getId().equals(appointment.getPatient().getId())) {
                response.put("message", "You are not authorized to cancel this appointment");
                return ResponseEntity.status(HttpStatus.FORBIDDEN).body(response);
            }

            appointmentRepository.delete(appointment);
            response.put("message", "Appointment cancelled successfully");
            return ResponseEntity.ok(response);

        } catch (Exception e) {
            response.put("message", "Error cancelling appointment: " + e.getMessage());
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(response);
        }
    }

    // 7. A doctor's appointments on one date, optionally filtered by patient name.
    @Transactional
    public Map<String, Object> getAppointment(String pname, LocalDate date, String token) {
        Map<String, Object> result = new HashMap<>();

        String email = tokenService.extractIdentifier(token);
        Doctor doctor = doctorRepository.findByEmail(email);
        if (doctor == null) {
            result.put("appointments", new ArrayList<AppointmentDTO>());
            result.put("message", "Doctor not found");
            return result;
        }

        LocalDateTime start = date.atStartOfDay();
        LocalDateTime end = date.atTime(LocalTime.MAX);

        // The front end sends the text "null" when no name is typed
        boolean hasName = pname != null && !pname.isBlank() && !pname.equalsIgnoreCase("null");

        List<Appointment> appointments = hasName
                ? appointmentRepository.findByDoctorIdAndPatient_NameContainingIgnoreCaseAndAppointmentTimeBetween(
                        doctor.getId(), pname, start, end)
                : appointmentRepository.findByDoctorIdAndAppointmentTimeBetween(doctor.getId(), start, end);

        List<AppointmentDTO> dtos = new ArrayList<>();
        for (Appointment a : appointments) {
            dtos.add(toDTO(a));
        }

        result.put("appointments", dtos);
        return result;
    }

    // 8. Change the status of an appointment (e.g. 0 = scheduled, 1 = completed).
    @Transactional
    public void changeStatus(long id, int status) {
        appointmentRepository.updateStatus(status, id);
    }

    // Converts an Appointment entity into the AppointmentDTO sent to the front end.
    private AppointmentDTO toDTO(Appointment a) {
        Doctor d = a.getDoctor();
        Patient p = a.getPatient();
        return new AppointmentDTO(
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
        );
    }
}