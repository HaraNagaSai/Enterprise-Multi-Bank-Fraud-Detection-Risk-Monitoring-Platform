package com.bank.frauddetection.config;

import com.bank.frauddetection.entity.Role;
import com.bank.frauddetection.entity.User;
import com.bank.frauddetection.enums.RoleType;
import com.bank.frauddetection.enums.PasswordStatus;
import com.bank.frauddetection.enums.UserStatus;
import com.bank.frauddetection.repository.RoleRepository;
import com.bank.frauddetection.repository.UserRepository;
import java.util.Arrays;
import java.util.Set;
import org.springframework.dao.EmptyResultDataAccessException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.crypto.password.PasswordEncoder;

@Configuration
public class DataInitializer {

    @Bean
    @ConditionalOnProperty(name = "app.schema-initializer.enabled", havingValue = "true", matchIfMissing = true)
    ApplicationRunner seedBankingRoles(
            JdbcTemplate jdbcTemplate,
            RoleRepository roleRepository,
            UserRepository userRepository,
            PasswordEncoder passwordEncoder,
            @Value("${app.bootstrap.super-admin.username:superadmin}") String username,
            @Value("${app.bootstrap.super-admin.email:superadmin@bank.local}") String email,
            @Value("${app.bootstrap.super-admin.password:}") String password,
            @Value("${app.bootstrap.enabled:false}") boolean bootstrapEnabled,
            @Value("${app.bootstrap.super-admin.reset-password:false}") boolean resetBootstrapPassword
    ) {
        return args -> {
            migrateLegacyRole(jdbcTemplate, "ROLE_ADMIN", RoleType.SUPER_ADMIN.name());
            migrateLegacyRole(jdbcTemplate, "ROLE_ANALYST", RoleType.FRAUD_ANALYST.name());
            migrateLegacyRole(jdbcTemplate, "ROLE_MANAGER", RoleType.RISK_OFFICER.name());
            migrateLegacyRole(jdbcTemplate, "ROLE_AUDITOR", RoleType.AUDITOR.name());
            migrateLegacyRole(jdbcTemplate, "ROLE_USER", RoleType.FRAUD_ANALYST.name());

            Arrays.stream(RoleType.values())
                    .forEach(roleType -> roleRepository.findByName(roleType)
                            .orElseGet(() -> roleRepository.save(new Role(roleType))));

            if (!bootstrapEnabled) {
                return;
            }
            if (password == null || password.length() < 12) {
                throw new IllegalStateException(
                        "SUPER_ADMIN_PASSWORD must be configured with at least 12 characters when bootstrap administration is enabled"
                );
            }
            if (!userRepository.existsByUsername(username)) {
                Role platformAdmin = roleRepository.findByName(RoleType.PLATFORM_ADMIN).orElseThrow();
                Role superAdmin = roleRepository.findByName(RoleType.SUPER_ADMIN).orElseThrow();
                User user = new User();
                user.setUsername(username);
                user.setEmail(email);
                user.setFullName("Bootstrap Super Admin");
                user.setPasswordHash(passwordEncoder.encode(password));
                user.setRoles(Set.of(platformAdmin, superAdmin));
                userRepository.save(user);
            } else {
                User user = userRepository.findByUsername(username).orElseThrow();
                Role platformAdmin = roleRepository.findByName(RoleType.PLATFORM_ADMIN).orElseThrow();
                Role superAdmin = roleRepository.findByName(RoleType.SUPER_ADMIN).orElseThrow();
                user.getRoles().add(platformAdmin);
                user.getRoles().add(superAdmin);
                if (resetBootstrapPassword) {
                    user.setPasswordHash(passwordEncoder.encode(password));
                    user.setEnabled(true);
                    user.setStatus(UserStatus.ACTIVE);
                    user.setPasswordStatus(PasswordStatus.PERMANENT);
                    user.setMustChangePassword(false);
                    user.setTemporaryPasswordExpiresAt(null);
                    user.setFailedLoginAttempts(0);
                    user.setAccountLockedUntil(null);
                    user.setMfaEnabled(false);
                    user.setMfaSecret(null);
                    user.setMfaEnabledAt(null);
                    user.setMfaChallengeHash(null);
                    user.setMfaChallengeExpiresAt(null);
                }
                userRepository.save(user);
            }
        };
    }


    private void migrateLegacyRole(JdbcTemplate jdbcTemplate, String oldName, String newName) {
        Long oldId = roleId(jdbcTemplate, oldName);
        if (oldId == null) {
            return;
        }

        Long newId = roleId(jdbcTemplate, newName);
        if (newId == null) {
            jdbcTemplate.update("update roles set name = ? where id = ?", newName, oldId);
            return;
        }

        jdbcTemplate.update("update user_roles set role_id = ? where role_id = ?", newId, oldId);
        jdbcTemplate.update("delete from roles where id = ?", oldId);
    }

    private Long roleId(JdbcTemplate jdbcTemplate, String name) {
        try {
            return jdbcTemplate.queryForObject("select id from roles where name = ?", Long.class, name);
        } catch (EmptyResultDataAccessException ex) {
            return null;
        }
    }
}
