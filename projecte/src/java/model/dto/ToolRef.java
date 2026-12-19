package model.dto;

import model.entities.Tool;

/**
 * Resum d'una eina dins d'un prompt. En les peticions només cal l'id.
 */
public class ToolRef {

    public Long id;
    public String nom;
    public String llenguatge;

    public ToolRef() {
    }

    public static ToolRef from(Tool t) {
        ToolRef r = new ToolRef();
        r.id = t.getId();
        r.nom = t.getNom();
        r.llenguatge = t.getLlenguatge();
        return r;
    }
}
