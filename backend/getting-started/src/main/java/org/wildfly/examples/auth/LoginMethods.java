package org.wildfly.examples.auth;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.inject.Any;
import jakarta.enterprise.inject.Instance;
import jakarta.inject.Inject;
import jakarta.ws.rs.NotFoundException;

import java.util.*;

/**
 * Registry of all {@link LoginMethod} beans in the deployment.
 * Adding a new way of logging in = adding one bean; nothing here changes.
 */
@ApplicationScoped
public class LoginMethods {

    private final Map<String, LoginMethod> byId = new LinkedHashMap<>();

    public LoginMethods() {}  // required by CDI for the client proxy

    @Inject
    public LoginMethods(@Any Instance<LoginMethod> all) {
        all.stream()
                .sorted(Comparator.comparing(LoginMethod::id))
                .forEach(method -> {
                    final LoginMethod previous = byId.putIfAbsent(method.id(), method);
                    if (previous != null) {
                        throw new IllegalStateException("Duplicate login method id '" + method.id() + "': "
                                + previous.getClass().getName() + " and " + method.getClass().getName());
                    }
                });
    }

    /** @throws NotFoundException (404) if no method has this id */
    public LoginMethod get(String id) {
        final LoginMethod method = byId.get(id);
        if (method == null) throw new NotFoundException("Unknown login method: " + id);
        return method;
    }

    public Collection<LoginMethod> all() {
        return Collections.unmodifiableCollection(byId.values());
    }
}
