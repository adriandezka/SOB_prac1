package model.dto;

import java.time.LocalDate;
import model.entities.Tool;

/**
 * Representació JSON d'una Tool. Sèpara la API de l'entitat JPA.
 * En PUT, un camp null significa "no canviar".
 */
public class ToolDTO {

    public Long id;
    public String nom;
    public String descripcio;
    public String llenguatge;
    public String codi;
    public String versio;
    public CustomerRef autor;
    public LocalDate dataCreacio;
    public Boolean privat;

    public ToolDTO() {
    }

    /** Representació completa. */
    public static ToolDTO fromEntity(Tool t) {
        ToolDTO d = new ToolDTO();
        d.id = t.getId();
        d.nom = t.getNom();
        d.descripcio = t.getDescripcio();
        d.llenguatge = t.getLlenguatge();
        d.codi = t.getCodi();
        d.versio = t.getVersio();
        d.autor = CustomerRef.from(t.getAutor());
        d.dataCreacio = t.getDataCreacio();
        d.privat = t.isPrivat();
        return d;
    }

    /** Vista reduïda que veu un anònim quan l'eina és privada: id, nom, autor i llenguatge. */
    public static ToolDTO summary(Tool t) {
        ToolDTO d = new ToolDTO();
        d.id = t.getId();
        d.nom = t.getNom();
        d.autor = CustomerRef.from(t.getAutor());
        d.llenguatge = t.getLlenguatge();
        return d;
    }
}
