package com.project.back_end.services;

import com.project.back_end.DTO.Login;
import com.project.back_end.models.Appointment;
import com.project.back_end.models.Doctor;
import com.project.back_end.repo.AppointmentRepository;
import com.project.back_end.repo.DoctorRepository;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

// 1. Service-layer class. Written in full because this package also has a
//    class called `Service`, and a short @Service would clash with it.
@org.springframework.stereotype.Service
public class DoctorService {

    private final DoctorRepository doctorRepository;
    private final AppointmentRepository appointmentRepository;
    private final TokenService tokenService;

    // 2. Constructor injection of dependencies
    public DoctorService(DoctorRepository doctorRepository,
                         AppointmentRepository appointmentRepository,
                         TokenService tokenService) {
        this.doctorRepository = doctorRepository;
        this.appointmentRepository = appointmentRepository;
        this.tokenService = tokenService;
    }

    // 4. Available slots for a doctor on a date, with booked slots removed.
    @Transactional
    public List<String> getDoctorAvailability(Long doctorId, LocalDate date) {
        Optional<Doctor> doctorOpt = doctorRepository.findById(doctorId);
        if (doctorOpt.isEmpty() || doctorOpt.get().getAvailableTimes() == null) {
            return new ArrayList<>();
        }

        List<Appointment> appointments = appointmentRepository.findByDoctorIdAndAppointmentTimeBetween(
                doctorId, date.atStartOfDay(), date.atTime(LocalTime.MAX));

        // Start times that are already booked on that date
        Set<LocalTime> booked = new HashSet<>();
        for (Appointment a : appointments) {
            if (a.getAppointmentTime() != null) {
                booked.add(a.getAppointmentTime().toLocalTime().truncatedTo(ChronoUnit.MINUTES));
            }
        }

        // Keep only the slots whose start time is not booked
        List<String> available = new ArrayList<>();
        for (String slot : doctorOpt.get().getAvailableTimes()) {
            LocalTime start = slotStart(slot);
            if (start != null && !booked.contains(start)) {
                available.add(slot);
            }
        }
        return available;
    }

    // 5. Save a new doctor: 1 = success, -1 = email already used, 0 = error.
    @Transactional
    public int saveDoctor(Doctor doctor) {
        try {
            if (doctorRepository.findByEmail(doctor.getEmail()) != null) {
                return -1;
            }
            doctorRepository.save(doctor);
            return 1;
        } catch (Exception e) {
            return 0;
        }
    }

    // 6. Update a doctor: 1 = success, -1 = not found, 0 = error.
    @Transactional
    public int updateDoctor(Doctor doctor) {
        try {
            if (doctor.getId() == null || doctorRepository.findById(doctor.getId()).isEmpty()) {
                return -1;
            }
            doctorRepository.save(doctor);
            return 1;
        } catch (Exception e) {
            return 0;
        }
    }

    // 7. All doctors, with their available times loaded.
    @Transactional
    public List<Doctor> getDoctors() {
        List<Doctor> doctors = doctorRepository.findAll();
        loadAvailableTimes(doctors);
        return doctors;
    }

    // 8. Delete a doctor and all their appointments: 1 = success, -1 = not found, 0 = error.
    @Transactional
    public int deleteDoctor(long id) {
        try {
            if (doctorRepository.findById(id).isEmpty()) {
                return -1;
            }
            appointmentRepository.deleteAllByDoctorId(id);
            doctorRepository.deleteById(id);
            return 1;
        } catch (Exception e) {
            return 0;
        }
    }

    // 9. Doctor login: returns a token if email and password match.
    public ResponseEntity<Map<String, String>> validateDoctor(Login login) {
        Map<String, String> response = new HashMap<>();

        try {
            Doctor doctor = doctorRepository.findByEmail(login.getIdentifier());

            if (doctor == null || !doctor.getPassword().equals(login.getPassword())) {
                response.put("message", "Invalid email or password");
                return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(response);
            }

            String token = tokenService.generateToken(doctor.getEmail());
            response.put("token", token);
            return ResponseEntity.ok(response);

        } catch (Exception e) {
            response.put("message", "Error during login: " + e.getMessage());
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(response);
        }
    }

    // 10. Doctors whose name contains the given text.
    @Transactional
    public Map<String, Object> findDoctorByName(String name) {
        List<Doctor> doctors = doctorRepository.findByNameLike(name);
        loadAvailableTimes(doctors);
        return wrap(doctors);
    }

    // 11. Filter by name, specialty and AM/PM availability.
    @Transactional
    public Map<String, Object> filterDoctorsByNameSpecilityandTime(String name, String specialty, String amOrPm) {
        List<Doctor> doctors = doctorRepository.findByNameContainingIgnoreCaseAndSpecialtyIgnoreCase(name, specialty);
        return wrap(filterDoctorByTime(doctors, amOrPm));
    }

    // 13. Filter by name and AM/PM availability.
    @Transactional
    public Map<String, Object> filterDoctorByNameAndTime(String name, String amOrPm) {
        List<Doctor> doctors = doctorRepository.findByNameLike(name);
        return wrap(filterDoctorByTime(doctors, amOrPm));
    }

    // 14. Filter by name and specialty.
    @Transactional
    public Map<String, Object> filterDoctorByNameAndSpecility(String name, String specilty) {
        List<Doctor> doctors = doctorRepository.findByNameContainingIgnoreCaseAndSpecialtyIgnoreCase(name, specilty);
        loadAvailableTimes(doctors);
        return wrap(doctors);
    }

    // 15. Filter by specialty and AM/PM availability.
    @Transactional
    public Map<String, Object> filterDoctorByTimeAndSpecility(String specilty, String amOrPm) {
        List<Doctor> doctors = doctorRepository.findBySpecialtyIgnoreCase(specilty);
        return wrap(filterDoctorByTime(doctors, amOrPm));
    }

    // 16. Filter by specialty (case-insensitive).
    @Transactional
    public Map<String, Object> filterDoctorBySpecility(String specilty) {
        List<Doctor> doctors = doctorRepository.findBySpecialtyIgnoreCase(specilty);
        loadAvailableTimes(doctors);
        return wrap(doctors);
    }

    // 17. Filter all doctors by AM/PM availability.
    @Transactional
    public Map<String, Object> filterDoctorsByTime(String amOrPm) {
        List<Doctor> doctors = doctorRepository.findAll();
        return wrap(filterDoctorByTime(doctors, amOrPm));
    }

    // 12. Keep doctors with at least one slot in the AM (before 12:00) or PM (12:00 or later).
    private List<Doctor> filterDoctorByTime(List<Doctor> doctors, String amOrPm) {
        loadAvailableTimes(doctors);

        if (amOrPm == null || amOrPm.isBlank()) {
            return doctors;
        }
        boolean wantAm = amOrPm.trim().equalsIgnoreCase("AM");
        boolean wantPm = amOrPm.trim().equalsIgnoreCase("PM");
        if (!wantAm && !wantPm) {
            return doctors;
        }

        List<Doctor> result = new ArrayList<>();
        for (Doctor doctor : doctors) {
            List<String> times = doctor.getAvailableTimes();
            if (times == null) {
                continue;
            }
            for (String slot : times) {
                LocalTime start = slotStart(slot);
                if (start == null) {
                    continue;
                }
                boolean isAm = start.getHour() < 12;
                if ((wantAm && isAm) || (wantPm && !isAm)) {
                    result.add(doctor);
                    break;
                }
            }
        }
        return result;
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

    // Touches each doctor's availableTimes so the lazy collection is loaded inside the transaction.
    private void loadAvailableTimes(List<Doctor> doctors) {
        for (Doctor doctor : doctors) {
            if (doctor.getAvailableTimes() != null) {
                doctor.getAvailableTimes().size();
            }
        }
    }

    // Wraps a list of doctors in the {"doctors": [...]} shape the front end expects.
    private Map<String, Object> wrap(List<Doctor> doctors) {
        Map<String, Object> result = new HashMap<>();
        result.put("doctors", doctors);
        return result;
    }
}