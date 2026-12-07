package dev.policypilot.security;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Endpoint de introspecção de identidade e escopo de departamentos do usuário autenticado.
 */
@RestController
@RequestMapping("/api/v1/auth")
public class AuthController {

    private final CurrentUserService currentUserService;

    public AuthController(CurrentUserService currentUserService) {
        this.currentUserService = currentUserService;
    }

    @GetMapping("/me")
    public UserProfileResponse me() {
        return UserProfileResponse.from(currentUserService.getCurrentUser());
    }
}
