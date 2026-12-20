package service;

import authn.AuthUtil;
import authn.Secured;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import jakarta.ejb.Stateless;
import jakarta.persistence.EntityManager;
import jakarta.persistence.NoResultException;
import jakarta.persistence.PersistenceContext;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.PUT;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.Context;
import jakarta.ws.rs.core.HttpHeaders;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;
import java.net.URI;
import model.dto.CustomerCreateDTO;
import model.dto.CustomerRef;
import model.dto.CustomerUpdateDTO;
import model.entities.Customer;

/**
 * REST Service for Customer resource.
 * Endpoints:
 * - GET /rest/api/v1/customer
 * - GET /rest/api/v1/customer/{id} (with HATEOAS links)
 * - PUT /rest/api/v1/customer/{id} (optional, requires @Secured)
 * 
 * @authors Lucas Sierra, Adrian Rusu
 */
@Stateless
@Path("customer")
public class CustomerFacadeREST extends AbstractFacade<Customer> {

    @PersistenceContext(unitName = "Homework1PU")
    private EntityManager em;

    public CustomerFacadeREST() {
        super(Customer.class);
    }

    @Override
    protected EntityManager getEntityManager() {
        return em;
    }

    /**
     * 1. GET /rest/api/v1/customer
     * Returns JSON list of all customers (passwords hidden via @JsonbTransient).
     */
    @GET
    @Produces(MediaType.APPLICATION_JSON)
    public Response getAllCustomers() {
        List<Customer> customers = em.createQuery("SELECT c FROM Customer c ORDER BY c.id ASC", Customer.class)
                .getResultList();
        // DTO sense contrasenya: no es retorna l'entitat JPA directament
        List<CustomerRef> result = new ArrayList<>();
        for (Customer c : customers) {
            result.add(CustomerRef.from(c));
        }
        return Response.ok(result).build();
    }

    /**
     * 2. GET /rest/api/v1/customer/{id}
     * Returns customer details with HATEOAS links to last added prompt and tool.
     * Supports both numeric ID and username lookup.
     */
    @GET
    @Path("{id}")
    @Produces(MediaType.APPLICATION_JSON)
    public Response getCustomerById(@PathParam("id") String idOrUser) {
        Customer customer = null;
        try {
            Long numId = Long.parseLong(idOrUser);
            customer = em.find(Customer.class, numId);
        } catch (NumberFormatException e) {
            // Not a numeric ID, try searching by username
            try {
                customer = em.createNamedQuery("Customer.findByUser", Customer.class)
                        .setParameter("user", idOrUser)
                        .getSingleResult();
            } catch (NoResultException ex) {
                customer = null;
            }
        }

        if (customer == null) {
            return Response.status(Response.Status.NOT_FOUND)
                    .entity("{\"error\": \"Customer not found\"}")
                    .build();
        }

        // Search last added prompt ID for this customer
        List<Long> lastPromptList = em.createQuery(
                "SELECT p.id FROM Prompt p WHERE p.autor = :customer ORDER BY p.id DESC", Long.class)
                .setParameter("customer", customer)
                .setMaxResults(1)
                .getResultList();

        // Search last added tool ID for this customer
        List<Long> lastToolList = em.createQuery(
                "SELECT t.id FROM Tool t WHERE t.autor = :customer ORDER BY t.id DESC", Long.class)
                .setParameter("customer", customer)
                .setMaxResults(1)
                .getResultList();

        // Build HATEOAS JSON using LinkedHashMap
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("id", customer.getId());
        result.put("nom", customer.getNom());
        result.put("user", customer.getUser());

        Map<String, Object> links = new LinkedHashMap<>();
        if (!lastPromptList.isEmpty()) {
            Map<String, String> promptLink = new HashMap<>();
            promptLink.put("href", "/prompt/" + lastPromptList.get(0));
            links.put("last-prompt-added", promptLink);
        }
        if (!lastToolList.isEmpty()) {
            Map<String, String> toolLink = new HashMap<>();
            toolLink.put("href", "/tool/" + lastToolList.get(0));
            links.put("last-tool-added", toolLink);
        }
        result.put("_links", links);

        return Response.ok(result).build();
    }

    /**
     * POST /rest/api/v1/customer (registre públic, sense autenticació)
     * 201 si es crea; 400 si falta un camp; 409 si el nom d'usuari ja existeix.
     */
    @POST
    @Consumes(MediaType.APPLICATION_JSON)
    @Produces(MediaType.APPLICATION_JSON)
    public Response registerCustomer(CustomerCreateDTO dto) {
        if (dto == null || isBlank(dto.nom) || isBlank(dto.user) || isBlank(dto.pass)) {
            return Response.status(Response.Status.BAD_REQUEST)
                    .entity(Map.of("error", "Cal indicar nom, usuari i contrasenya"))
                    .build();
        }
        String user = dto.user.trim();
        boolean exists = !em.createNamedQuery("Customer.findByUser", Customer.class)
                .setParameter("user", user)
                .getResultList().isEmpty();
        if (exists) {
            return Response.status(Response.Status.CONFLICT)
                    .entity(Map.of("error", "Aquest nom d'usuari ja existeix"))
                    .build();
        }

        Customer c = new Customer();
        c.setNom(dto.nom.trim());
        c.setUser(user);
        c.setPass(dto.pass);
        super.create(c);
        em.flush();

        URI location = URI.create("/customer/" + c.getId());
        return Response.created(location)
                .entity(Map.of("id", c.getId(), "message", "Client creat correctament"))
                .build();
    }

    private static boolean isBlank(String s) {
        return s == null || s.trim().isEmpty();
    }

    /**
     * GET /rest/api/v1/customer/login
     * Comprova les credencials HTTP Basic (@Secured) i retorna el perfil de l'usuari autenticat.
     * Serveix perquè la P2 validi el login: si el filtre accepta la petició, la contrasenya és correcta.
     */
    @GET
    @Secured
    @Path("login")
    @Produces(MediaType.APPLICATION_JSON)
    public Response login(@Context HttpHeaders headers) {
        Customer caller = AuthUtil.authenticate(headers, em);
        if (caller == null) {
            return Response.status(Response.Status.UNAUTHORIZED)
                    .entity(Map.of("error", "Credencials no vàlides"))
                    .build();
        }
        return Response.ok(CustomerRef.from(caller)).build();
    }

    /**
     * 3. PUT /rest/api/v1/customer/{id} (Optional)
     * Modifies customer details. Requires authentication.
     */
    @PUT
    @Secured
    @Path("{id}")
    @Consumes(MediaType.APPLICATION_JSON)
    @Produces(MediaType.APPLICATION_JSON)
    public Response updateCustomer(@PathParam("id") Long id, CustomerUpdateDTO updated, @Context HttpHeaders headers) {
        Customer caller = AuthUtil.authenticate(headers, em);
        if (caller == null) {
            return Response.status(Response.Status.UNAUTHORIZED)
                    .entity(Map.of("error", "Credencials no vàlides"))
                    .build();
        }
        // Només es pot modificar el propi perfil
        if (!caller.getId().equals(id)) {
            return Response.status(Response.Status.FORBIDDEN)
                    .entity(Map.of("error", "Només pots modificar el teu propi perfil"))
                    .build();
        }

        Customer existing = em.find(Customer.class, id);
        if (existing == null) {
            return Response.status(Response.Status.NOT_FOUND)
                    .entity("{\"error\": \"Customer not found\"}")
                    .build();
        }

        if (updated == null) {
            updated = new CustomerUpdateDTO();
        }

        // Canvi de nom d'usuari: no pot coincidir amb un altre client
        if (updated.user != null && !updated.user.trim().isEmpty() && !updated.user.equals(existing.getUser())) {
            List<Customer> sameUser = em.createNamedQuery("Customer.findByUser", Customer.class)
                    .setParameter("user", updated.user)
                    .getResultList();
            if (!sameUser.isEmpty()) {
                return Response.status(Response.Status.BAD_REQUEST)
                        .entity(Map.of("error", "Aquest nom d'usuari ja existeix"))
                        .build();
            }
        }

        // Canvi de contrasenya: cal confirmar la contrasenya actual
        if (updated.pass != null && !updated.pass.trim().isEmpty()) {
            if (updated.passActual == null || !updated.passActual.equals(existing.getPass())) {
                return Response.status(Response.Status.FORBIDDEN)
                        .entity(Map.of("error", "Cal la contrasenya actual (passActual) per canviar-la"))
                        .build();
            }
            existing.setPass(updated.pass);
        }
        if (updated.nom != null && !updated.nom.trim().isEmpty()) {
            existing.setNom(updated.nom);
        }
        if (updated.user != null && !updated.user.trim().isEmpty()) {
            existing.setUser(updated.user);
        }

        super.edit(existing);
        return Response.ok(CustomerRef.from(existing)).build();
    }
}
