package com.basewebapp.service.dto;

import com.basewebapp.security.access.Permission;

/**
 * Un permesso del catalogo, con le chiavi dei testi da tradurre nel client (B9b).
 *
 * @param code codice {@code area.azione}, da salvare nei ruoli
 * @param area area, per raggruppare i permessi
 * @param areaKey chiave del nome dell'area
 * @param labelKey chiave del nome del permesso
 * @param descriptionKey chiave della descrizione del permesso
 */
public record PermissionDTO(String code, String area, String areaKey, String labelKey, String descriptionKey) {
    public PermissionDTO(Permission permission) {
        this(
            permission.code(),
            permission.area(),
            "permissionArea." + permission.area(),
            "permission." + permission.code() + ".label",
            "permission." + permission.code() + ".description"
        );
    }
}
