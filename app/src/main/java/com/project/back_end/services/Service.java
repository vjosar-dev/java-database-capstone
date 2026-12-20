package com.project.back_end.services;

import com.project.back_end.DTO.Login;
import com.project.back_end.models.Admin;
import com.project.back_end.models.Appointment;
import com.project.back_end.models.Doctor;
import com.project.back_end.models.Patient;
import com.project.back_end.repo.AdminRepository;
import com.project.back_end.repo.DoctorRepository;
import com.project.back_end.repo.PatientRepository;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

import java.time.LocalDate;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.time.temporal.ChronoUnit;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

// 1. Service-layer class. The annotation is written in full because this class
//    is itself called `Service`, so a short @Service would refer to this class.
@org.springframework.stereotype.Service
public class Service {

    private final TokenService tokenService;
    private final AdminRepository adminRepository;
    private final DoctorRepository doctorRepository;
    private final PatientRepository patientRepository;
    private final DoctorService doctorService;
    private final PatientService patientService;

    // 2. Constructor injection of all dependencies
    public Service(TokenService tokenService,
                   AdminRepository adminRepository,
                   DoctorRepository doctorRepository,
                   PatientRepository patientRepository,
                   DoctorService doctorService,
                   PatientService patientService) {
        this.tokenService = tokenService;
        this.adminRepository = adminRepository;
        this.doctorRepository = doctorRepository;
        this.patientRepository = patientRepository;
        this.doctorService = doctorService;
        this.patientService = patientService;
    }

    // 3. Check a token for a role ("admin", "doctor" or "patient").
    //    Valid -> 200 with an EMPTY map. Invalid or expired -> 401 with a message.
    public ResponseEntity<Map<String, String>> validateToken(String token, String user) {
        Map<String, String> response = new HashMap<>();
        try {
            if (!tokenService.validateToken(token, user)) {
                response.put("message", "Invalid or expired token");
                return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(response);
            }
            return ResponseEntity.ok(response);
        } catch (Exception e) {
            response.put("message", "Invalid or expired token");
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(response);
        }
    }

    // 4. Admin login: returns a token if username and password match.
    public ResponseEntity<Map<String, String>> validateAdmin(Admin receivedAdmin) {
        Map<String, String> response = new HashMap<>();
        try {
            Admin admin = adminRepository.findByUsername(receivedAdmin.getUsername());

            if (admin == null || !admin.getPassword().equals(receivedAdmin.getPassword())) {
                response.put("message", "Invalid username or password");
                return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(response);
            }

            response.put("token", tokenService.generateToken(admin.getUsername()));
            return ResponseEntity.ok(response);

        } catch (Exception e) {
            response.put("message", "Error during admin login: " + e.getMessage());
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(response);
        }
    }

    // 5. Filter doctors by any combination of name, specialty and time (AM/PM).
    //    With no filters, all doctors are returned.
    public Map<String, Object> filterDoctor(String name, String specialty, String time) {
        boolean hasName = present(name);
        boolean hasSpecialty = present(specialty);
        boolean hasTime = present(time);

        if (hasName && hasSpecialty && hasTime) {
            return doctorService.filterDoctorsByNameSpecilityandTime(name, specialty, time);
        }
        if (hasName && hasTime) {
            return doctorService.filterDoctorByNameAndTime(name, time);
        }
        if (hasName && hasSpecialty) {
            return doctorService.filterDoctorByNameAndSpecility(name, specialty);
        }
        if (hasSpecialty && hasTime) {
            return doctorService.filterDoctorByTimeAndSpecility(specialty, time);
        }
        if (hasName) {
            return doctorService.findDoctorByName(name);
        }
        if (hasSpecialty) {
            return doctorService.filterDoctorBySpecility(specialty);
        }
        if (hasTime) {
            return doctorService.filterDoctorsByTime(time);
        }

        Map<String, Object> result = new HashMap<>();
        result.put("doctors", doctorService.getDoctors());
        return result;
    }

    // 6. Is the requested time one of the doctor's free slots on that date?
    //    1 = valid, 0 = time unavailable, -1 = doctor doesn't exist.
    public int validateAppointment(Appointment appointment) {
        if (appointment.getDoctor() == null || appointment.getDoctor().getId() == null) {
            return -1;
        }
        Long doctorId = appointment.getDoctor().getId();

        Optional<Doctor> doctorOpt = doctorRepository.findById(doctorId);
        if (doctorOpt.isEmpty()) {
            return -1;
        }
        if (appointment.getAppointmentTime() == null) {
            return 0;
        }

        LocalDate date = appointment.getAppointmentTime().toLocalDate();
        LocalTime requested = appointment.getAppointmentTime().toLocalTime().truncatedTo(ChronoUnit.MINUTES);

        List<String> availableSlots = doctorService.getDoctorAvailability(doctorId, date);
        for (String slot : availableSlots) {
            LocalTime start = slotStart(slot);
            if (requested.equals(start)) {
                return 1;
            }
        }
        return 0;
    }

    // 7. true = no patient with this email or phone yet (OK to register), false = already exists.
    public boolean validatePatient(Patient patient) {
        try {
            return patientRepository.findByEmailOrPhone(patient.getEmail(), patient.getPhone()) == null;
        } catch (Exception e) {
            // More than one match also means the patient already exists
            return false;
        }
    }

    // 8. Patient login: returns a token if email and password match.
    public ResponseEntity<Map<String, String>> validatePatientLogin(Login login) {
        Map<String, String> response = new HashMap<>();
        try {
            Patient patient = patientRepository.findByEmail(login.getIdentifier());

            if (patient == null || !patient.getPassword().equals(login.getPassword())) {
                response.put("message", "Invalid email or password");
                return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(response);
            }

            response.put("token", tokenService.generateToken(patient.getEmail()));
            return ResponseEntity.ok(response);

        } catch (Exception e) {
            response.put("message", "Error during patient login: " + e.getMessage());
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(response);
        }
    }

    // 9. Filter the logged-in patient's appointments by condition ("past"/"future")
    //    and/or doctor name. With no filters, all their appointments are returned.
    public ResponseEntity<Map<String, Object>> filterPatient(String condition, String name, String token) {
        Map<String, Object> response = new HashMap<>();
        try {
            String email = tokenService.extractIdentifier(token);
            Patient patient = patientRepository.findByEmail(email);
            if (patient == null) {
                response.put("message", "Patient not found or invalid token");
                return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(response);
            }

            boolean hasCondition = present(condition);
            boolean hasName = present(name);

            if (hasCondition && hasName) {
                return patientService.filterByDoctorAndCondition(condition, name, patient.getId());
            }
            if (hasCondition) {
                return patientService.filterByCondition(condition, patient.getId());
            }
            if (hasName) {
                return patientService.filterByDoctor(name, patient.getId());
            }
            return patientService.getPatientAppointment(patient.getId(), token);

        } catch (Exception e) {
            response.put("message", "Error filtering appointments: " + e.getMessage());
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(response);
        }
    }

    // A filter counts as given if it isn't empty and isn't the text "null"
    // (the front end sends "null" for empty filters in the URL).
    private boolean present(String value) {
        return value != null && !value.isBlank() && !value.equalsIgnoreCase("null");
    }

    // Reads the start time of a slot such as "09:00-10:00", "9:00" or "09:00 AM".
    private LocalTime slotStart(String slot) {
        if (slot == null || slot.isBlank()) {
            return null;
        }
        String start = slot.split("-")[0].trim().toUpperCase(Locale.ENGLISH);
        try {
            if (start.endsWith("AM") || start.endsWith("PM")) {
                return LocalTime.parse(start.replaceAll("\\s+", ""),
                        DateTimeFormatter.ofPattern("h:mma", Locale.ENGLISH));
            }
            return LocalTime.parse(start, DateTimeFormatter.ofPattern("H:mm"));
        } catch (DateTimeParseException e) {
            return null;
        }
    }
}