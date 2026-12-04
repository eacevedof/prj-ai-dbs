package modules.aichat.infrastructure.controllers;

import javafx.beans.property.BooleanProperty;

/**
 * Una conexion de la lista: id, nombre, motor, si es de produccion, si la IA la puede consultar en el siguiente envio y
 * si puede escribir en ella sin preguntar ("Escritura IA").
 */
record AiChatConnectionRow(
    String uuid, String name, String engine, boolean isProduction, BooleanProperty selected, BooleanProperty writeSelected
) {
}
