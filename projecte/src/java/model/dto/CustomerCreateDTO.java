package model.dto;

/**
 * Cos d'entrada per a POST /rest/api/v1/customer (registre públic).
 * Els tres camps són obligatoris.
 */
public class CustomerCreateDTO {

    public String nom;
    public String user;
    public String pass;

    public CustomerCreateDTO() {
    }
}
