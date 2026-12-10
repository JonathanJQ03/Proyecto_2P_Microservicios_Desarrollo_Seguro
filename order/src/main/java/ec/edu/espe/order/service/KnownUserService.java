package ec.edu.espe.order.service;

import ec.edu.espe.order.client.AuthenticatedUser;
import ec.edu.espe.order.entity.KnownUser;
import ec.edu.espe.order.repository.KnownUserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.StringJoiner;

@Service
@RequiredArgsConstructor
public class KnownUserService {

    private final KnownUserRepository repository;

    @Transactional
    public KnownUser upsert(AuthenticatedUser user) {

        KnownUser knownUser = repository.findById(user.userId())
                .orElseGet(KnownUser::new);

        StringJoiner roles = new StringJoiner(",");
        if (user.roles() != null) {
            user.roles().forEach(roles::add);
        }

        knownUser.setUserId(user.userId());
        knownUser.setUsername(user.username());
        knownUser.setEmail(user.email());
        knownUser.setRoles(roles.toString());
        knownUser.setActive(true);
        knownUser.setSyncedAt(Instant.now());

        return repository.save(knownUser);
    }
}
