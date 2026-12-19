package authn;

import jakarta.persistence.EntityManager;
import jakarta.persistence.NoResultException;
import jakarta.ws.rs.core.HttpHeaders;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.List;
import model.dto.CustomerRef;
import model.entities.Customer;

/**
 * Utilitats d'autenticació HTTP Basic compartides per tots els recursos REST.
 * Substitueix les còpies de isAuthenticated() que hi havia a cada recurs.
 */
public final class AuthUtil {

    private static final String PREFIX = "Basic ";

    private AuthUtil() {
    }

    /**
     * Retorna el Customer autenticat amb la capçalera Authorization, o null
     * si no hi ha credencials o no són vàlides.
     */
    public static Customer authenticate(HttpHeaders headers, EntityManager em) {
        if (headers == null) {
            return null;
        }
        List<String> values = headers.getRequestHeader(HttpHeaders.AUTHORIZATION);
        if (values == null || values.isEmpty()) {
            return null;
        }
        String auth = values.get(0);
        if (!auth.startsWith(PREFIX)) {
            return null;
        }
        try {
            String decoded = new String(
                    Base64.getDecoder().decode(auth.substring(PREFIX.length()).trim()),
                    StandardCharsets.UTF_8);
            // Separem només pel primer ':' perquè la contrasenya pot contenir ':'
            int sep = decoded.indexOf(':');
            if (sep < 0) {
                return null;
            }
            String username = decoded.substring(0, sep);
            String password = decoded.substring(sep + 1);

            Customer c = em.createNamedQuery("Customer.findByUser", Customer.class)
                    .setParameter("user", username)
                    .getSingleResult();
            return password.equals(c.getPass()) ? c : null;
        } catch (IllegalArgumentException | NoResultException e) {
            return null;
        }
    }

    /** True si el sol·licitant és el propietari (mateix id de Customer). */
    public static boolean isOwner(Customer caller, Customer owner) {
        return caller != null && owner != null
                && caller.getId() != null
                && caller.getId().equals(owner.getId());
    }

    /** Busca un Customer per id o per nom d'usuari. Retorna null si no existeix. */
    public static Customer findCustomer(EntityManager em, CustomerRef ref) {
        if (ref == null) {
            return null;
        }
        if (ref.id != null) {
            return em.find(Customer.class, ref.id);
        }
        if (ref.user != null) {
            try {
                return em.createNamedQuery("Customer.findByUser", Customer.class)
                        .setParameter("user", ref.user)
                        .getSingleResult();
            } catch (NoResultException e) {
                return null;
            }
        }
        return null;
    }
}
