package dev.policypilot.security;

import java.util.List;

/**
 * Constantes das roles OIDC do realm {@code policypilot} e códigos de departamentos corporativos.
 */
public final class SecurityRoles {

    public static final String ROLE_ADMIN = "ROLE_ADMIN";
    public static final String ROLE_DEPT_RH = "ROLE_DEPT_RH";
    public static final String ROLE_DEPT_TI = "ROLE_DEPT_TI";
    public static final String ROLE_DEPT_FINANCEIRO = "ROLE_DEPT_FINANCEIRO";

    public static final String DEPT_GERAL = "GERAL";
    public static final String DEPT_RH = "RH";
    public static final String DEPT_TI = "TI";
    public static final String DEPT_FINANCEIRO = "FINANCEIRO";

    public static final List<String> ALL_DEPARTMENTS = List.of(
            DEPT_GERAL,
            DEPT_RH,
            DEPT_TI,
            DEPT_FINANCEIRO);

    private SecurityRoles() {
    }
}
