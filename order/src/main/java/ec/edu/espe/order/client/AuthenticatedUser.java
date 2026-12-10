package ec.edu.espe.order.client;

import java.util.List;
import java.util.UUID;

public record AuthenticatedUser(
        UUID userId,
        String username,
        String email,
        List<String> roles
) {
    public boolean hasRole(String role) {
        return roles != null && roles.stream()
                .anyMatch(candidate -> candidate.equalsIgnoreCase(role));
    }
}
