package modules.shared.infrastructure.components.console;

import java.util.ArrayList;
import java.util.List;

/**
 * El historial de una consola (MongoDB, Redis): las ordenes lanzadas sin repetir, la ultima al final, y la posicion
 * por la que se va con las flechas arriba y abajo. Pasado el final, una linea vacia (la orden nueva).
 */
public final class ConsoleHistoryComponent {

    private final List<String> commandLines = new ArrayList<>();
    private int position;

    private ConsoleHistoryComponent() {
    }

    public static ConsoleHistoryComponent getInstance() {
        return new ConsoleHistoryComponent();
    }

    /**
     * La orden pasa al final (si ya estaba, sale de donde estaba) y la posicion queda detras de ella.
     */
    public void add(String commandLine) {
        commandLines.remove(commandLine);
        commandLines.add(commandLine);
        position = commandLines.size();
    }

    public boolean isEmpty() {
        return commandLines.isEmpty();
    }

    /**
     * step -1 = la anterior, 1 = la siguiente; sin salirse del historial (el final es la linea vacia).
     */
    public void move(int step) {
        position = Math.max(0, Math.min(commandLines.size(), position + step));
    }

    /**
     * La orden de la posicion actual; "" pasado el final.
     */
    public String getCurrentCommandLine() {
        return position < commandLines.size() ? commandLines.get(position) : "";
    }
}
