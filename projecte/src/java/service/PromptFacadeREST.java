package service;

import authn.AuthUtil;
import authn.Secured;
import java.net.URI;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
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
import model.dto.PromptDTO;
import model.dto.ToolDTO;
import model.dto.ToolRef;
import model.entities.Customer;
import model.entities.Prompt;
import model.entities.Tool;

/**
 * REST Service for Prompt resource.
 * Endpoints:
 * - GET    /rest/api/v1/prompt?author=&tag=      (públic; privats reduïts si anònim)
 * - GET    /rest/api/v1/prompt/{id}              (privat: cal auth)
 * - POST   /rest/api/v1/prompt                   (auth; l'autor ha de ser l'usuari autenticat)
 * - PUT    /rest/api/v1/prompt/{id}              (auth; només l'autor)
 * - GET    /rest/api/v1/prompt/{id}/tools        (privat: cal auth)
 * - PUT    /rest/api/v1/prompt/{id}/tools        (auth; només l'autor)
 *
 * @authors Lucas Sierra, Adrian Rusu
 */
@Stateless
@Path("prompt")
public class PromptFacadeREST extends AbstractFacade<Prompt> {

    @PersistenceContext(unitName = "Homework1PU")
    private EntityManager em;

    public PromptFacadeREST() {
        super(Prompt.class);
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
     * 1. GET /rest/api/v1/prompt?author=${author}&tag=${tag}
     * Llista prompts ordenats per títol, filtrats a la base de dades.
     */
    @GET
    @Produces(MediaType.APPLICATION_JSON)
    public Response getPrompts(
            @QueryParam("author") String author,
            @QueryParam("tag") String tag,
            @Context HttpHeaders headers) {

        StringBuilder jpql = new StringBuilder("SELECT p FROM Prompt p WHERE 1=1 ");
        Map<String, Object> params = new java.util.HashMap<>();

        if (author != null && !author.trim().isEmpty()) {
            jpql.append("AND (LOWER(p.autor.user) = LOWER(:author) OR LOWER(p.autor.nom) = LOWER(:author)) ");
            params.put("author", author.trim());
        }
        if (tag != null && !tag.trim().isEmpty()) {
            jpql.append("AND :tag MEMBER OF p.etiquetes ");
            params.put("tag", tag.trim().toLowerCase());
        }
        jpql.append("ORDER BY p.titol ASC");

        TypedQuery<Prompt> query = em.createQuery(jpql.toString(), Prompt.class);
        for (Map.Entry<String, Object> entry : params.entrySet()) {
            query.setParameter(entry.getKey(), entry.getValue());
        }

        boolean authenticated = AuthUtil.authenticate(headers, em) != null;

        List<PromptDTO> result = new ArrayList<>();
        for (Prompt p : query.getResultList()) {
            result.add(p.isPrivat() && !authenticated
                    ? PromptDTO.summary(p)
                    : PromptDTO.fromEntity(p));
        }
        return Response.ok(result).build();
    }

    /**
     * 2. GET /rest/api/v1/prompt/{id}
     * Detall complet. Si és privat, cal autenticació.
     */
    @GET
    @Path("{id}")
    @Produces(MediaType.APPLICATION_JSON)
    public Response getPromptById(@PathParam("id") Long id, @Context HttpHeaders headers) {
        Prompt prompt = super.find(id);
        if (prompt == null) {
            return error(Response.Status.NOT_FOUND, "Prompt not found");
        }
        if (prompt.isPrivat() && AuthUtil.authenticate(headers, em) == null) {
            return error(Response.Status.UNAUTHORIZED, "Prompt is private, authentication required");
        }
        return Response.ok(PromptDTO.fromEntity(prompt)).build();
    }

    /**
     * 3. POST /rest/api/v1/prompt
     * Crea un prompt. L'autor indicat ha de ser l'usuari autenticat.
     */
    @POST
    @Secured
    @Consumes(MediaType.APPLICATION_JSON)
    @Produces(MediaType.APPLICATION_JSON)
    public Response createPrompt(PromptDTO dto, @Context HttpHeaders headers) {
        Customer caller = AuthUtil.authenticate(headers, em);
        if (caller == null) {
            return error(Response.Status.UNAUTHORIZED, "Credencials no vàlides");
        }
        if (dto.titol == null || dto.titol.trim().isEmpty()) {
            return error(Response.Status.BAD_REQUEST, "El títol del prompt no pot ser buit");
        }
        if (dto.plantilla == null || dto.plantilla.trim().isEmpty()) {
            return error(Response.Status.BAD_REQUEST, "La plantilla (contingut) del prompt és obligatòria");
        }
        if (dto.autor == null) {
            return error(Response.Status.BAD_REQUEST, "Cal indicar l'autor del prompt");
        }

        Customer author = AuthUtil.findCustomer(em, dto.autor);
        if (author == null) {
            return error(Response.Status.BAD_REQUEST, "L'autor indicat no existeix al sistema");
        }
        if (!AuthUtil.isOwner(caller, author)) {
            return error(Response.Status.FORBIDDEN, "Només pots crear prompts amb el teu propi usuari");
        }

        Set<Tool> tools = new HashSet<>();
        if (dto.tools != null) {
            for (ToolRef ref : dto.tools) {
                if (ref == null || ref.id == null) {
                    return error(Response.Status.BAD_REQUEST, "L'identificador d'eina és obligatori per associar-la");
                }
                Tool t = em.find(Tool.class, ref.id);
                if (t == null) {
                    return error(Response.Status.BAD_REQUEST, "L'eina amb ID " + ref.id + " no existeix al sistema");
                }
                tools.add(t);
            }
        }

        Prompt prompt = new Prompt();
        prompt.setTitol(dto.titol);
        prompt.setDescripcio(dto.descripcio);
        prompt.setPlantilla(dto.plantilla);
        prompt.setAutor(author);
        prompt.setEtiquetes(dto.etiquetes != null ? new HashSet<>(dto.etiquetes) : new HashSet<>());
        prompt.setPrivat(Boolean.TRUE.equals(dto.privat));
        prompt.setDataCreacio(dto.dataCreacio != null ? dto.dataCreacio : LocalDate.now());
        prompt.setTools(tools);

        super.create(prompt);
        em.flush();

        URI location = URI.create("/prompt/" + prompt.getId());
        return Response.created(location)
                .entity(Map.of("id", prompt.getId(), "message", "Prompt creat correctament"))
                .build();
    }

    /**
     * 4. PUT /rest/api/v1/prompt/{id}
     * Modifica un prompt. Només l'autor. Els camps null no es toquen
     * (en particular, un PUT sense "privat" no el fa públic).
     */
    @PUT
    @Secured
    @Path("{id}")
    @Consumes(MediaType.APPLICATION_JSON)
    @Produces(MediaType.APPLICATION_JSON)
    public Response updatePrompt(@PathParam("id") Long id, PromptDTO dto, @Context HttpHeaders headers) {
        Customer caller = AuthUtil.authenticate(headers, em);
        if (caller == null) {
            return error(Response.Status.UNAUTHORIZED, "Credencials no vàlides");
        }
        Prompt existing = super.find(id);
        if (existing == null) {
            return error(Response.Status.NOT_FOUND, "Prompt not found");
        }
        if (!AuthUtil.isOwner(caller, existing.getAutor())) {
            return error(Response.Status.FORBIDDEN, "Només l'autor pot modificar aquest prompt");
        }

        if (dto.titol != null && !dto.titol.trim().isEmpty()) {
            existing.setTitol(dto.titol);
        }
        if (dto.descripcio != null) {
            existing.setDescripcio(dto.descripcio);
        }
        if (dto.plantilla != null && !dto.plantilla.trim().isEmpty()) {
            existing.setPlantilla(dto.plantilla);
        }
        if (dto.etiquetes != null) {
            existing.setEtiquetes(new HashSet<>(dto.etiquetes));
        }
        if (dto.privat != null) {
            existing.setPrivat(dto.privat);
        }

        super.edit(existing);
        return Response.ok(PromptDTO.fromEntity(existing)).build();
    }

    /**
     * DELETE /rest/api/v1/prompt/{id}
     * Esborra un prompt. Només l'autor. Les etiquetes i les relacions amb eines
     * (taula PROMPT_TOOL) s'esborren amb el prompt; les eines no s'esborren.
     */
    @DELETE
    @Secured
    @Path("{id}")
    @Produces(MediaType.APPLICATION_JSON)
    public Response deletePrompt(@PathParam("id") Long id, @Context HttpHeaders headers) {
        Customer caller = AuthUtil.authenticate(headers, em);
        if (caller == null) {
            return error(Response.Status.UNAUTHORIZED, "Credencials no vàlides");
        }
        Prompt existing = super.find(id);
        if (existing == null) {
            return error(Response.Status.NOT_FOUND, "Prompt not found");
        }
        if (!AuthUtil.isOwner(caller, existing.getAutor())) {
            return error(Response.Status.FORBIDDEN, "Només l'autor pot esborrar aquest prompt");
        }
        super.remove(existing);
        return Response.noContent().build();
    }

    /**
     * 5. GET /rest/api/v1/prompt/{id}/tools
     * Eines associades. 404 si el prompt no existeix o no té eines.
     */
    @GET
    @Path("{id}/tools")
    @Produces(MediaType.APPLICATION_JSON)
    public Response getPromptTools(@PathParam("id") Long id, @Context HttpHeaders headers) {
        Prompt prompt = super.find(id);
        if (prompt == null) {
            return error(Response.Status.NOT_FOUND, "Prompt not found");
        }
        if (prompt.isPrivat() && AuthUtil.authenticate(headers, em) == null) {
            return error(Response.Status.UNAUTHORIZED, "Prompt is private, authentication required");
        }
        if (prompt.getTools() == null || prompt.getTools().isEmpty()) {
            return error(Response.Status.NOT_FOUND, "No hi ha eines associades a aquest prompt");
        }
        List<ToolDTO> tools = new ArrayList<>();
        for (Tool t : prompt.getTools()) {
            tools.add(ToolDTO.fromEntity(t));
        }
        return Response.ok(tools).build();
    }

    /**
     * 6. PUT /rest/api/v1/prompt/{id}/tools
     * Substitueix les eines del prompt per la llista d'ids. Només l'autor.
     */
    @PUT
    @Secured
    @Path("{id}/tools")
    @Consumes(MediaType.APPLICATION_JSON)
    @Produces(MediaType.APPLICATION_JSON)
    public Response updatePromptTools(@PathParam("id") Long id, List<Long> toolIds, @Context HttpHeaders headers) {
        Customer caller = AuthUtil.authenticate(headers, em);
        if (caller == null) {
            return error(Response.Status.UNAUTHORIZED, "Credencials no vàlides");
        }
        Prompt prompt = super.find(id);
        if (prompt == null) {
            return error(Response.Status.NOT_FOUND, "Prompt not found");
        }
        if (!AuthUtil.isOwner(caller, prompt.getAutor())) {
            return error(Response.Status.FORBIDDEN, "Només l'autor pot modificar les eines d'aquest prompt");
        }

        Set<Tool> newTools = new HashSet<>();
        if (toolIds != null) {
            for (Long toolId : toolIds) {
                Tool t = em.find(Tool.class, toolId);
                if (t == null) {
                    return error(Response.Status.BAD_REQUEST, "L'eina amb ID " + toolId + " no existeix");
                }
                newTools.add(t);
            }
        }
        prompt.setTools(newTools);
        super.edit(prompt);

        List<ToolDTO> out = new ArrayList<>();
        for (Tool t : newTools) {
            out.add(ToolDTO.fromEntity(t));
        }
        return Response.ok(out).build();
    }
}
