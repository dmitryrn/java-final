package ru.dmitry.mediaportal.service;

import ru.dmitry.mediaportal.dto.AuthResponse;
import ru.dmitry.mediaportal.dto.LoginRequest;
import ru.dmitry.mediaportal.dto.RegisterRequest;
import ru.dmitry.mediaportal.dto.RegisterResponse;
import ru.dmitry.mediaportal.entity.Role;
import ru.dmitry.mediaportal.entity.UserEntity;
import ru.dmitry.mediaportal.exception.ConflictException;
import ru.dmitry.mediaportal.repository.UserRepository;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.dao.DataIntegrityViolationException;

import java.sql.SQLException;

@Service
public class AuthService {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final AuthenticationManager authenticationManager;
    private final JwtService jwtService;

    public AuthService(
            UserRepository userRepository,
            PasswordEncoder passwordEncoder,
            AuthenticationManager authenticationManager,
            JwtService jwtService) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.authenticationManager = authenticationManager;
        this.jwtService = jwtService;
    }

    public RegisterResponse register(RegisterRequest request) {
        String username = request.username().trim();
        if (userRepository.existsByUsername(username)) {
            throw new ConflictException("Username is already registered");
        }

        try {
            UserEntity user = userRepository.saveAndFlush(new UserEntity(
                    username,
                    passwordEncoder.encode(request.password()),
                    Role.USER));
            return new RegisterResponse(user.getId(), user.getUsername());
        } catch (DataIntegrityViolationException exception) {
            if (isUniqueViolation(exception) && userRepository.existsByUsername(username)) {
                throw new ConflictException("Username is already registered");
            }
            throw exception;
        }
    }

    public AuthResponse login(LoginRequest request) {
        Authentication authentication = authenticationManager.authenticate(
                new UsernamePasswordAuthenticationToken(request.username(), request.password()));

        String role = authentication.getAuthorities().stream()
                .findFirst()
                .map(authority -> authority.getAuthority().replace("ROLE_", ""))
                .orElse(Role.USER.name());

        return new AuthResponse(
                jwtService.createToken(authentication.getName(), role),
                "Bearer");
    }

    private boolean isUniqueViolation(Throwable exception) {
        for (Throwable cause = exception; cause != null; cause = cause.getCause()) {
            if (cause instanceof SQLException sqlException && "23505".equals(sqlException.getSQLState())) {
                return true;
            }
        }
        return false;
    }
}
