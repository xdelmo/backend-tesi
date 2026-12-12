package com.apexflow.service;

import com.apexflow.exception.OperazioneVietataException;
import com.apexflow.model.User;
import com.apexflow.repository.UserRepository;
import com.apexflow.util.QueryFilterParser;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

@Service
@Transactional(readOnly = true)
public class UserService {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final List<String> emailDemo;

    public UserService(UserRepository userRepository, PasswordEncoder passwordEncoder,
                       @Value("${apexflow.demo.protected-emails}") List<String> emailDemo) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.emailDemo = emailDemo.stream().map(UserService::normalizzaEmail).toList();
    }

    public Page<User> getUsers(Map<String, String> params) {
        Map<String, String> filtri = new HashMap<>(params);
        filtri.keySet().removeIf(k -> k.startsWith("password"));
        if ("password".equals(filtri.get("_sort"))) filtri.remove("_sort");
        Pageable pageable = QueryFilterParser.getPageable(filtri);
        Specification<User> spec = QueryFilterParser.parse(filtri);
        return userRepository.findAll(spec, pageable);
    }

    public Optional<User> getUserById(Long id) {
        return userRepository.findById(id);
    }

    @Transactional
    public User createUser(User user) {
        user.setId(null);
        user.setCreatedAt(null);
        user.setUpdatedAt(null);
        user.setEmail(normalizzaEmail(user.getEmail()));
        if (user.getPassword() != null) user.setPassword(passwordEncoder.encode(user.getPassword()));
        return userRepository.save(user);
    }

    @Transactional
    public Optional<User> updateUser(Long id, User details, boolean chiamanteAdmin) {
        return userRepository.findById(id).map(u -> {
            String nuovaEmail = normalizzaEmail(details.getEmail());
            boolean cambiaRuolo = details.getRole() != null && !details.getRole().equals(u.getRole());
            boolean cambiaEmail = nuovaEmail != null && !nuovaEmail.equals(u.getEmail());
            boolean cambiaPassword = details.getPassword() != null && !details.getPassword().isBlank();
            if (cambiaRuolo && !chiamanteAdmin) {
                throw new OperazioneVietataException("Solo un amministratore può cambiare il ruolo");
            }
            if (isDemo(u) && (cambiaRuolo || cambiaEmail || cambiaPassword)) {
                throw new OperazioneVietataException("Ruolo, email e password degli account demo non si possono modificare");
            }
            if (details.getName() != null) u.setName(details.getName());
            if (cambiaEmail) u.setEmail(nuovaEmail);
            if (cambiaPassword) u.setPassword(passwordEncoder.encode(details.getPassword()));
            if (cambiaRuolo) u.setRole(details.getRole());
            if (details.getAvatar() != null) u.setAvatar(details.getAvatar());
            return userRepository.save(u);
        });
    }

    @Transactional
    public boolean deleteUser(Long id) {
        return userRepository.findById(id).map(u -> {
            if (isDemo(u)) {
                throw new OperazioneVietataException("Gli account demo non si possono eliminare");
            }
            userRepository.delete(u);
            return true;
        }).orElse(false);
    }

    private boolean isDemo(User u) {
        return u.getEmail() != null && emailDemo.contains(normalizzaEmail(u.getEmail()));
    }

    private static String normalizzaEmail(String email) {
        return email == null ? null : email.trim().toLowerCase(Locale.ROOT);
    }
}
