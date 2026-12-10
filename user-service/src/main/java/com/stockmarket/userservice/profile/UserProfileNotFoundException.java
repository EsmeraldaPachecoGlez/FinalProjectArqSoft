package com.stockmarket.userservice.profile;

public class UserProfileNotFoundException extends RuntimeException {

    public UserProfileNotFoundException() {
        super("No existe un perfil para el usuario autenticado");
    }
}
