package model.dto;

/**
 * Cos d'entrada per a PUT /rest/api/v1/customer/{id}.
 * A diferència de Customer, aquí el camp pass SÍ es llegeix del JSON
 * (Customer.pass és @JsonbTransient i no s'accepta a les peticions).
 * Tots els camps són opcionals: null = no canviar.
 * Per canviar la contrasenya cal enviar també passActual (la contrasenya actual).
 */
public class CustomerUpdateDTO {

    public String nom;
    public String user;
    public String pass;
    public String passActual;

    public CustomerUpdateDTO() {
    }
}
