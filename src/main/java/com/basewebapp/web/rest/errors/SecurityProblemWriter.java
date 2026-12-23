package com.basewebapp.web.rest.errors;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import tools.jackson.databind.json.JsonMapper;

/**
 * Corpo {@code application/problem+json} dei rifiuti della security chain (B9), che non passano da
 * {@link ExceptionTranslator}: stessi campi, con {@code message} {@code error.http.<stato>}.
 */
final class SecurityProblemWriter {

    private static final JsonMapper JSON_MAPPER = JsonMapper.builder().build();

    private SecurityProblemWriter() {}

    static void write(HttpServletRequest request, HttpServletResponse response, HttpStatus status, String detail) throws IOException {
        Map<String, Object> problem = new LinkedHashMap<>();
        problem.put("type", ErrorConstants.DEFAULT_TYPE.toString());
        problem.put("title", status.getReasonPhrase());
        problem.put("status", status.value());
        problem.put("detail", detail);
        problem.put("path", request.getRequestURI());
        problem.put("message", "error.http." + status.value());
        response.setContentType(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());
        response.getWriter().write(JSON_MAPPER.writeValueAsString(problem));
    }
}
