package model.dto;

import model.entities.Customer;

/**
 * Referència o resum d'un Customer dins de les respostes i peticions REST.
 * Mai inclou la contrasenya.
 */
public class CustomerRef {

    public Long id;
    public String user;
    public String nom;

    public CustomerRef() {
    }

    public static CustomerRef from(Customer c) {
        if (c == null) {
            return null;
        }
        CustomerRef r = new CustomerRef();
        r.id = c.getId();
        r.user = c.getUser();
        r.nom = c.getNom();
        return r;
    }
}
