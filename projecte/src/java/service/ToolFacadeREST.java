package service;

import authn.AuthUtil;
import authn.Secured;
import java.net.URI;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import jakarta.ejb.Stateless;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import jakarta.persistence.TypedQuery;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.DELETE;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.PUT;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.QueryParam;
import jakarta.ws.rs.core.Context;
import jakarta.ws.rs.core.HttpHeaders;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;
import model.dto.ToolDTO;
import model.entities.Customer;
import model.entities.Prompt;
import model.entities.Tool;

/**
 * REST Service for Tool resource.
 * Endpoints:
 * - GET    /rest/api/v1/tool?author=&language=   (públic; privats reduïdes si anònim)
 * - GET    /rest/api/v1/tool/{id}                (privat: cal auth)
 * - POST   /rest/api/v1/tool                     (auth; l'autor ha de ser l'usuari autenticat)
 * - PUT    /rest/api/v1/tool/{id}                (auth; només l'autor)
 * - DELETE /rest/api/v1/tool/{id}                (auth; només l'autor; es desvincula dels prompts)
 *
 * @authors Lucas Sierra, Adrian Rusu
 */
@Stateless
@Path("tool")
public class ToolFacadeREST extends AbstractFacade<Tool> {

    @PersistenceContext(unitName = "Homework1PU")
    private EntityManager em;

    public ToolFacadeREST() {
        super(Tool.class);
    }

    @Override
    protected EntityManager getEntityManager() {
        return em;
    }

    /** Resposta d'error amb cos JSON {"error": "..."}. */
    private static Response error(Response.Status status, String missatge) {
        return Response.status(status).entity(Map.of("error", missatge)).build();
    }

    /**
     * 1. GET /rest/api/v1/tool?author=${author}&language=${language}
     * Llista eines filtrades a la base de dades i ordenades per nom.
     */
    @GET
    @Produces(MediaType.APPLICATION_JSON)
    public Response getTools(
            @QueryParam("author") String author,
            @QueryParam("language") String language,
            @Context HttpHeaders headers) {

        StringBuilder jpql = new StringBuilder("SELECT t FROM Tool t WHERE 1=1 ");
        Map<String, Object> params = new HashMap<>();

        if (author != null && !author.trim().isEmpty()) {
            jpql.append("AND (LOWER(t.autor.user) = LOWER(:author) OR LOWER(t.autor.nom) = LOWER(:author)) ");
            params.put("author", author.trim());
        }
        if (language != null && !language.trim().isEmpty()) {
            jpql.append("AND LOWER(t.llenguatge) = LOWER(:language) ");
            params.put("language", language.trim());
        }
        jpql.append("ORDER BY t.nom ASC");

        TypedQuery<Tool> query = em.createQuery(jpql.toString(), Tool.class);
        for (Map.Entry<String, Object> entry : params.entrySet()) {
            query.setParameter(entry.getKey(), entry.getValue());
        }

        boolean authenticated = AuthUtil.authenticate(headers, em) != null;

        List<ToolDTO> result = new ArrayList<>();
        for (Tool t : query.getResultList()) {
            result.add(t.isPrivat() && !authenticated
                    ? ToolDTO.summary(t)
                    : ToolDTO.fromEntity(t));
        }
        return Response.ok(result).build();
    }

    /**
     * 2. GET /rest/api/v1/tool/{id}
     * Detall de l'eina. Si és privada, cal autenticació.
     */
    @GET
    @Path("{id}")
    @Produces(MediaType.APPLICATION_JSON)
    public Response getToolById(@PathParam("id") Long id, @Context HttpHeaders headers) {
        Tool tool = super.find(id);
        if (tool == null) {
            return error(Response.Status.NOT_FOUND, "Tool not found");
        }
        if (tool.isPrivat() && AuthUtil.authenticate(headers, em) == null) {
            return error(Response.Status.UNAUTHORIZED, "Tool is private, authentication required");
        }
        return Response.ok(ToolDTO.fromEntity(tool)).build();
    }

    /**
     * 3. POST /rest/api/v1/tool
     * Crea una eina. L'autor indicat ha de ser l'usuari autenticat.
     */
    @POST
    @Secured
    @Consumes(MediaType.APPLICATION_JSON)
    @Produces(MediaType.APPLICATION_JSON)
    public Response createTool(ToolDTO dto, @Context HttpHeaders headers) {
        Customer caller = AuthUtil.authenticate(headers, em);
        if (caller == null) {
            return error(Response.Status.UNAUTHORIZED, "Credencials no vàlides");
        }
        if (dto.nom == null || dto.nom.trim().isEmpty()) {
            return error(Response.Status.BAD_REQUEST, "El nom de l'eina no pot ser buit");
        }
        if (dto.codi == null || dto.codi.trim().isEmpty()) {
            return error(Response.Status.BAD_REQUEST, "El codi de l'eina no pot ser buit");
        }
        if (dto.autor == null) {
            return error(Response.Status.BAD_REQUEST, "Cal indicar l'autor de l'eina");
        }

        Customer author = AuthUtil.findCustomer(em, dto.autor);
        if (author == null) {
            return error(Response.Status.BAD_REQUEST, "L'autor indicat no existeix al sistema");
        }
        if (!AuthUtil.isOwner(caller, author)) {
            return error(Response.Status.FORBIDDEN, "Només pots crear eines amb el teu propi usuari");
        }

        Tool tool = new Tool();
        tool.setNom(dto.nom);
        tool.setDescripcio(dto.descripcio);
        tool.setCodi(dto.codi);
        tool.setLlenguatge(dto.llenguatge == null || dto.llenguatge.trim().isEmpty() ? "Python" : dto.llenguatge);
        tool.setVersio(dto.versio);
        tool.setAutor(author);
        tool.setPrivat(Boolean.TRUE.equals(dto.privat));
        tool.setDataCreacio(dto.dataCreacio != null ? dto.dataCreacio : LocalDate.now());

        super.create(tool);
        em.flush();

        URI location = URI.create("/tool/" + tool.getId());
        return Response.created(location)
                .entity(Map.of("id", tool.getId(), "message", "Eina creada correctament"))
                .build();
    }

    /**
     * 4. PUT /rest/api/v1/tool/{id}
     * Modifica una eina. Només l'autor. Els camps null no es toquen
     * (en particular, un PUT sense "privat" no la fa pública).
     */
    @PUT
    @Secured
    @Path("{id}")
    @Consumes(MediaType.APPLICATION_JSON)
    @Produces(MediaType.APPLICATION_JSON)
    public Response updateTool(@PathParam("id") Long id, ToolDTO dto, @Context HttpHeaders headers) {
        Customer caller = AuthUtil.authenticate(headers, em);
        if (caller == null) {
            return error(Response.Status.UNAUTHORIZED, "Credencials no vàlides");
        }
        Tool existing = super.find(id);
        if (existing == null) {
            return error(Response.Status.NOT_FOUND, "Tool not found");
        }
        if (!AuthUtil.isOwner(caller, existing.getAutor())) {
            return error(Response.Status.FORBIDDEN, "Només l'autor pot modificar aquesta eina");
        }

        if (dto.nom != null && !dto.nom.trim().isEmpty()) {
            existing.setNom(dto.nom);
        }
        if (dto.descripcio != null) {
            existing.setDescripcio(dto.descripcio);
        }
        if (dto.codi != null && !dto.codi.trim().isEmpty()) {
            existing.setCodi(dto.codi);
        }
        if (dto.llenguatge != null && !dto.llenguatge.trim().isEmpty()) {
            existing.setLlenguatge(dto.llenguatge);
        }
        if (dto.versio != null) {
            existing.setVersio(dto.versio);
        }
        if (dto.privat != null) {
            existing.setPrivat(dto.privat);
        }

        super.edit(existing);
        return Response.ok(ToolDTO.fromEntity(existing)).build();
    }

    /**
     * 5. DELETE /rest/api/v1/tool/{id}
     * Esborra una eina. Només l'autor. Abans la treu de tots els prompts
     * que la usen, perquè la clau forània no impedeixi el borrat (500).
     */
    @DELETE
    @Secured
    @Path("{id}")
    @Produces(MediaType.APPLICATION_JSON)
    public Response deleteTool(@PathParam("id") Long id, @Context HttpHeaders headers) {
        Customer caller = AuthUtil.authenticate(headers, em);
        if (caller == null) {
            return error(Response.Status.UNAUTHORIZED, "Credencials no vàlides");
        }
        Tool existing = super.find(id);
        if (existing == null) {
            return error(Response.Status.NOT_FOUND, "Tool not found");
        }
        if (!AuthUtil.isOwner(caller, existing.getAutor())) {
            return error(Response.Status.FORBIDDEN, "Només l'autor pot esborrar aquesta eina");
        }

        List<Prompt> prompts = em.createQuery(
                "SELECT p FROM Prompt p WHERE :tool MEMBER OF p.tools", Prompt.class)
                .setParameter("tool", existing)
                .getResultList();
        for (Prompt p : prompts) {
            p.getTools().remove(existing);
        }

        super.remove(existing);
        return Response.ok(Map.of("message", "Tool deleted successfully")).build();
    }
}
