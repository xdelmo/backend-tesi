package com.apexflow.service;

import com.apexflow.model.User;
import com.apexflow.repository.UserRepository;
import com.apexflow.util.QueryFilterParser;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

@Service
@Transactional(readOnly = true)
public class UserService {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;

    public UserService(UserRepository userRepository, PasswordEncoder passwordEncoder) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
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
        user.setEmail(normalizzaEmail(user.getEmail()));
        if (user.getPassword() != null) user.setPassword(passwordEncoder.encode(user.getPassword()));
        return userRepository.save(user);
    }

    @Transactional
    public Optional<User> updateUser(Long id, User details) {
        return userRepository.findById(id).map(u -> {
            if (details.getName() != null) u.setName(details.getName());
            if (details.getEmail() != null) u.setEmail(normalizzaEmail(details.getEmail()));
            if (details.getPassword() != null && !details.getPassword().isBlank()) u.setPassword(passwordEncoder.encode(details.getPassword()));
            if (details.getRole() != null) u.setRole(details.getRole());
            if (details.getAvatar() != null) u.setAvatar(details.getAvatar());
            return userRepository.save(u);
        });
    }

    @Transactional
    public boolean deleteUser(Long id) {
        if (userRepository.existsById(id)) {
            userRepository.deleteById(id);
            return true;
        }
        return false;
    }

    private static String normalizzaEmail(String email) {
        return email == null ? null : email.trim().toLowerCase(Locale.ROOT);
    }
}
