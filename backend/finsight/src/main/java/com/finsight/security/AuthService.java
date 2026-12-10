package com.finsight.security;

// Signup and login logic, including password hashing and failed-login limits

import com.finsight.exceptions.InvalidCredentialsException;
import com.finsight.model.User;
import com.finsight.repository.UserRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

@Service
public class AuthService {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final LoginAttemptService loginAttempts;

    @Autowired
    public AuthService(
            UserRepository userRepository,
            PasswordEncoder passwordEncoder,
            JwtService jwtService,
            LoginAttemptService loginAttempts) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
        // Unit tests that don't mock LoginAttemptService get a real one instead of null.
        this.loginAttempts = loginAttempts != null ? loginAttempts : new LoginAttemptService();
    }

    /** Kept so existing tests that build AuthService by hand still compile. */
    public AuthService(
            UserRepository userRepository,
            PasswordEncoder passwordEncoder,
            JwtService jwtService) {
        this(userRepository, passwordEncoder, jwtService, new LoginAttemptService());
    }

    public User signup(String fullName, String email, String phoneNumber, String rawPassword) {

        if (userRepository.existsByEmail(email)) {
            throw new IllegalArgumentException("Email is already registered");
        }

        User user = new User();
        user.setFullName(fullName);
        user.setEmail(email);
        user.setPhoneNumber(phoneNumber);
        user.setPasswordHash(passwordEncoder.encode(rawPassword));

        return userRepository.save(user);
    }

    public String login(String email, String rawPassword) {

        // Blocked emails are refused before the password is even checked.
        loginAttempts.checkNotLocked(email);

        User user = userRepository.findByEmail(email).orElse(null);

        // Same message for every failure, so nobody can tell which emails have accounts.
        if (user == null
                || !passwordEncoder.matches(rawPassword, user.getPasswordHash())
                || !user.isEnabled()) {
            loginAttempts.recordFailure(email);
            throw new InvalidCredentialsException();
        }

        loginAttempts.recordSuccess(email);
        return jwtService.generateToken(user.getEmail());
    }
}
