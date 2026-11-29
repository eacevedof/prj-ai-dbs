package modules.mongo.infrastructure.controllers;

/**
 * Un nodo del arbol de MongoTabController: una BD (collectionName null), una coleccion con su recuento, o un aviso
 * (cargando, error).
 */
record MongoNode(String databaseName, String collectionName, long count, boolean isLoading) {
}
