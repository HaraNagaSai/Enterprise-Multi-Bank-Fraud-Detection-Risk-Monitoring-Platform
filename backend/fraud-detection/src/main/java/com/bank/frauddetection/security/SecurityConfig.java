package com.bank.frauddetection.security;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.ProviderManager;
import org.springframework.security.authentication.dao.DaoAuthenticationProvider;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;

@Configuration
@EnableMethodSecurity
public class SecurityConfig {

    @Bean
    SecurityFilterChain securityFilterChain(
            HttpSecurity http,
            JwtAuthenticationFilter jwtAuthenticationFilter,
            PasswordChangeRequiredFilter passwordChangeRequiredFilter,
            RateLimitFilter rateLimitFilter
    ) throws Exception {
        return http
                .csrf(csrf -> csrf.disable())
                .cors(Customizer.withDefaults())
                .headers(headers -> headers
                        .contentSecurityPolicy(csp -> csp.policyDirectives("default-src 'none'; frame-ancestors 'none'"))
                        .frameOptions(frame -> frame.deny())
                )
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .exceptionHandling(exceptions -> exceptions
                        .authenticationEntryPoint((request, response, authException) -> writeSecurityError(
                                response,
                                HttpServletResponse.SC_UNAUTHORIZED,
                                "AUTHENTICATION_REQUIRED",
                                "Authentication is required"
                        ))
                        .accessDeniedHandler((request, response, accessDeniedException) -> writeSecurityError(
                                response,
                                HttpServletResponse.SC_FORBIDDEN,
                                "ACCESS_DENIED",
                                "You do not have permission to access this resource"
                        )))
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers("/api/auth/login", "/api/auth/mfa/complete", "/api/auth/refresh",
                                "/api/auth/forgot-password", "/api/auth/reset-password",
                                "/actuator/health").permitAll()
                        .requestMatchers("/actuator/**").hasAnyRole("PLATFORM_ADMIN", "SUPER_ADMIN")
                        .requestMatchers("/api/auth/me", "/api/auth/change-password").authenticated()
                        .requestMatchers(HttpMethod.GET, "/api/notifications/**").authenticated()
                        .requestMatchers(HttpMethod.PATCH, "/api/notifications/**").authenticated()
                        .requestMatchers("/api/banks/**").hasAnyRole("PLATFORM_ADMIN", "SUPER_ADMIN")
                        .requestMatchers("/api/branches/**").hasAnyRole("PLATFORM_ADMIN", "SUPER_ADMIN", "BANK_ADMIN")
                        .requestMatchers(HttpMethod.GET, "/api/customers/**", "/api/accounts/**", "/api/beneficiaries/**").hasAnyRole("PLATFORM_ADMIN", "SUPER_ADMIN", "BANK_ADMIN", "BRANCH_MANAGER", "FRAUD_ANALYST", "RISK_OFFICER", "AUDITOR")
                        .requestMatchers(HttpMethod.POST, "/api/customers/**", "/api/accounts/**").hasAnyRole("PLATFORM_ADMIN", "SUPER_ADMIN", "BANK_ADMIN", "BRANCH_MANAGER")
                        .requestMatchers(HttpMethod.POST, "/api/beneficiaries/**").hasAnyRole("PLATFORM_ADMIN", "SUPER_ADMIN", "BANK_ADMIN", "BRANCH_MANAGER", "FRAUD_ANALYST")
                        .requestMatchers(HttpMethod.PATCH, "/api/customers/**", "/api/accounts/**", "/api/beneficiaries/**").hasAnyRole("PLATFORM_ADMIN", "SUPER_ADMIN", "BANK_ADMIN", "BRANCH_MANAGER", "FRAUD_ANALYST")
                        .requestMatchers(HttpMethod.GET, "/api/security-incidents/**").hasAnyRole("PLATFORM_ADMIN", "SUPER_ADMIN", "BANK_ADMIN", "AUDITOR")
                        .requestMatchers(HttpMethod.POST, "/api/security-incidents/**").hasAnyRole("PLATFORM_ADMIN", "SUPER_ADMIN", "BANK_ADMIN")
                        .requestMatchers(HttpMethod.PATCH, "/api/security-incidents/**").hasAnyRole("PLATFORM_ADMIN", "SUPER_ADMIN", "BANK_ADMIN")
                        .requestMatchers(HttpMethod.GET, "/api/audit-logs/**").hasAnyRole("PLATFORM_ADMIN", "SUPER_ADMIN", "BANK_ADMIN", "AUDITOR")
                        .requestMatchers(HttpMethod.GET, "/api/ml/**").hasAnyRole("PLATFORM_ADMIN", "SUPER_ADMIN", "BANK_ADMIN", "RISK_OFFICER", "AUDITOR")
                        .requestMatchers(HttpMethod.GET, "/api/dashboard/**").hasAnyRole("PLATFORM_ADMIN", "SUPER_ADMIN", "BANK_ADMIN", "BRANCH_MANAGER", "FRAUD_ANALYST", "RISK_OFFICER", "AUDITOR")
                        .requestMatchers(HttpMethod.GET, "/api/reports/**").hasAnyRole("PLATFORM_ADMIN", "SUPER_ADMIN", "BANK_ADMIN", "RISK_OFFICER", "AUDITOR")
                        .requestMatchers(HttpMethod.POST, "/api/reports/daily-summary/send-now").hasAnyRole("PLATFORM_ADMIN", "SUPER_ADMIN")
                        .requestMatchers("/api/reports/**").hasAnyRole("PLATFORM_ADMIN", "SUPER_ADMIN")
                        .requestMatchers(HttpMethod.POST, "/api/transactions/ingest").hasAnyRole("PLATFORM_ADMIN", "SUPER_ADMIN", "BANK_ADMIN", "BRANCH_MANAGER")
                        .requestMatchers(HttpMethod.DELETE, "/api/transactions/**").hasAnyRole("PLATFORM_ADMIN", "SUPER_ADMIN")
                        .requestMatchers(HttpMethod.POST, "/api/transactions/**").hasAnyRole("PLATFORM_ADMIN", "SUPER_ADMIN", "BRANCH_MANAGER", "FRAUD_ANALYST")
                        .requestMatchers(HttpMethod.PUT, "/api/transactions/**").hasAnyRole("PLATFORM_ADMIN", "SUPER_ADMIN", "BRANCH_MANAGER", "FRAUD_ANALYST")
                        .requestMatchers(HttpMethod.PATCH, "/api/transactions/**").hasAnyRole("PLATFORM_ADMIN", "SUPER_ADMIN", "BRANCH_MANAGER", "FRAUD_ANALYST")
                        .requestMatchers(HttpMethod.GET, "/api/transactions/**").hasAnyRole("PLATFORM_ADMIN", "SUPER_ADMIN", "BANK_ADMIN", "BRANCH_MANAGER", "FRAUD_ANALYST", "RISK_OFFICER", "AUDITOR")
                        .requestMatchers(HttpMethod.GET, "/api/fraud/**", "/api/alerts/**").hasAnyRole("PLATFORM_ADMIN", "SUPER_ADMIN", "BANK_ADMIN", "BRANCH_MANAGER", "FRAUD_ANALYST", "RISK_OFFICER", "AUDITOR")
                        .requestMatchers(HttpMethod.POST, "/api/fraud/**").hasAnyRole("PLATFORM_ADMIN", "SUPER_ADMIN", "FRAUD_ANALYST")
                        .requestMatchers(HttpMethod.PATCH, "/api/fraud/**", "/api/alerts/**").hasAnyRole("PLATFORM_ADMIN", "SUPER_ADMIN", "FRAUD_ANALYST")
                        .requestMatchers(HttpMethod.POST, "/api/agent/risk-assessment/**", "/api/agent/alerts/**").hasAnyRole("PLATFORM_ADMIN", "SUPER_ADMIN", "BANK_ADMIN", "FRAUD_ANALYST", "RISK_OFFICER")
                        .requestMatchers(HttpMethod.GET, "/api/agent/**").hasAnyRole("PLATFORM_ADMIN", "SUPER_ADMIN", "BANK_ADMIN", "FRAUD_ANALYST", "RISK_OFFICER", "AUDITOR")
                        // Fraud Investigation Assistant chatbot
                        .requestMatchers("/api/fraud-assistant/**").hasAnyRole("PLATFORM_ADMIN", "SUPER_ADMIN", "BANK_ADMIN", "FRAUD_ANALYST", "RISK_OFFICER", "AUDITOR")
                        .requestMatchers("/api/users/bank-admins/**").hasAnyRole("PLATFORM_ADMIN", "SUPER_ADMIN")
                        .requestMatchers("/api/users/employees/**").hasRole("BANK_ADMIN")
                        .requestMatchers("/api/users/**", "/api/settings/**").hasAnyRole("PLATFORM_ADMIN", "SUPER_ADMIN", "BANK_ADMIN")
                        // Gap 4: Rule Policies
                        .requestMatchers(HttpMethod.GET, "/api/rules/policies/**").hasAnyRole("PLATFORM_ADMIN", "SUPER_ADMIN", "BANK_ADMIN", "RISK_OFFICER", "AUDITOR")
                        .requestMatchers(HttpMethod.POST, "/api/rules/policies/**").hasAnyRole("PLATFORM_ADMIN", "SUPER_ADMIN", "BANK_ADMIN")
                        .requestMatchers(HttpMethod.PUT, "/api/rules/policies/**").hasAnyRole("PLATFORM_ADMIN", "SUPER_ADMIN", "BANK_ADMIN")
                        .requestMatchers(HttpMethod.DELETE, "/api/rules/policies/**").hasAnyRole("PLATFORM_ADMIN", "SUPER_ADMIN", "BANK_ADMIN")
                        // Gap 5: Feedback Loop
                        .requestMatchers(HttpMethod.POST, "/api/feedback/**").hasAnyRole("PLATFORM_ADMIN", "SUPER_ADMIN", "BANK_ADMIN", "FRAUD_ANALYST", "RISK_OFFICER")
                        .requestMatchers(HttpMethod.GET, "/api/feedback/**").hasAnyRole("PLATFORM_ADMIN", "SUPER_ADMIN", "BANK_ADMIN", "FRAUD_ANALYST", "RISK_OFFICER", "AUDITOR")
                        // Gap 2: Context Risk Analysis
                        .requestMatchers(HttpMethod.GET, "/api/context-risk/**").hasAnyRole("PLATFORM_ADMIN", "SUPER_ADMIN", "BANK_ADMIN", "FRAUD_ANALYST", "RISK_OFFICER", "AUDITOR")
                        .anyRequest().authenticated()
                )
                .addFilterBefore(rateLimitFilter, UsernamePasswordAuthenticationFilter.class)
                .addFilterBefore(jwtAuthenticationFilter, UsernamePasswordAuthenticationFilter.class)
                .addFilterAfter(passwordChangeRequiredFilter, JwtAuthenticationFilter.class)
                .build();
    }

    @Bean
    AuthenticationManager authenticationManager(UserDetailsService userDetailsService, PasswordEncoder passwordEncoder) {
        DaoAuthenticationProvider provider = new DaoAuthenticationProvider(userDetailsService);
        provider.setPasswordEncoder(passwordEncoder);
        return new ProviderManager(provider);
    }

    @Bean
    PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    private static void writeSecurityError(HttpServletResponse response, int status, String code, String message)
            throws java.io.IOException {
        response.setStatus(status);
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.getWriter().write("{\"code\":\"" + code + "\",\"message\":\"" + message + "\"}");
    }
}
