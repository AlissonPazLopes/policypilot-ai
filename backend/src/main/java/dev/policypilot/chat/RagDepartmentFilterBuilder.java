package dev.policypilot.chat;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import org.springframework.ai.vectorstore.filter.Filter;
import org.springframework.ai.vectorstore.filter.FilterExpressionBuilder;
import org.springframework.stereotype.Component;

import dev.policypilot.document.DocumentMetadataKeys;
import dev.policypilot.security.CurrentUser;

/**
 * Constrói a {@link Filter.Expression} do {@code VectorStore} exclusivamente a partir
 * dos departamentos autorizados no JWT do usuário autenticado.
 *
 * <p>Nunca aceita parâmetros de departamento enviados no corpo da requisição HTTP.</p>
 */
@Component
public class RagDepartmentFilterBuilder {

    public Filter.Expression buildFor(CurrentUser currentUser) {
        if (currentUser == null) {
            throw new IllegalStateException("Authenticated user is required to build department filter");
        }
        Set<String> allowedDepartments = currentUser.allowedDepartments();
        if (allowedDepartments == null || allowedDepartments.isEmpty()) {
            throw new IllegalStateException("Authenticated user has no allowed departments");
        }
        List<Object> departments = new ArrayList<>(allowedDepartments);
        return new FilterExpressionBuilder()
                .in(DocumentMetadataKeys.DEPARTMENT, departments)
                .build();
    }
}
