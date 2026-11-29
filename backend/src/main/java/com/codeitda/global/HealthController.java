package com.codeitda.global;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class HealthController {

	static final String HEALTH_PATH = "/api/v1/health";

	@GetMapping(HEALTH_PATH)
	public HealthResponse health() {
		return new HealthResponse("UP");
	}

	public record HealthResponse(String status) {
	}
}
