package modules.redis.infrastructure.controllers;

/**
 * Un nodo del arbol de claves de RedisTabController: una carpeta (prefijo, fullKey null, con su numero de claves) o una
 * clave con su tipo y TTL.
 */
record RedisKeyNode(String label, String fullKey, String type, long ttlMs, int count) {
}
