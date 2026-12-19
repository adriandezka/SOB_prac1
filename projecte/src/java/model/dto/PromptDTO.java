package model.dto;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import model.entities.Prompt;
import model.entities.Tool;

/**
 * Representació JSON d'un Prompt. Sèpara la API de l'entitat JPA.
 * En PUT, un camp null significa "no canviar".
 */
public class PromptDTO {

    public Long id;
    public String titol;
    public String descripcio;
    public String plantilla;
    public CustomerRef autor;
    public Set<String> etiquetes;
    public LocalDate dataCreacio;
    public Boolean privat;
    public List<ToolRef> tools;

    public PromptDTO() {
    }

    /** Representació completa. */
    public static PromptDTO fromEntity(Prompt p) {
        PromptDTO d = new PromptDTO();
        d.id = p.getId();
        d.titol = p.getTitol();
        d.descripcio = p.getDescripcio();
        d.plantilla = p.getPlantilla();
        d.autor = CustomerRef.from(p.getAutor());
        d.etiquetes = p.getEtiquetes() == null ? new HashSet<>() : new HashSet<>(p.getEtiquetes());
        d.dataCreacio = p.getDataCreacio();
        d.privat = p.isPrivat();
        d.tools = new ArrayList<>();
        if (p.getTools() != null) {
            for (Tool t : p.getTools()) {
                d.tools.add(ToolRef.from(t));
            }
        }
        return d;
    }

    /** Vista reduïda que veu un anònim quan el prompt és privat: id, títol, autor i data. */
    public static PromptDTO summary(Prompt p) {
        PromptDTO d = new PromptDTO();
        d.id = p.getId();
        d.titol = p.getTitol();
        d.autor = CustomerRef.from(p.getAutor());
        d.dataCreacio = p.getDataCreacio();
        return d;
    }
}
