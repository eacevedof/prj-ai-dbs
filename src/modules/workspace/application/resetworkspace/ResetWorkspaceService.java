package modules.workspace.application.resetworkspace;

import modules.shared.domain.Primitives;

import modules.workspace.infrastructure.repositories.QueryTabsWriterSqliteRepository;
import modules.workspace.infrastructure.repositories.WorkspaceStateWriterSqliteRepository;

/**
 * "Restablecer espacio de trabajo": deja la app como el primer dia en lo que recuerda de la ventana (los filtros del
 * panel, la BD activa de cada conexion, las carpetas y el ultimo fichero de los dialogos y las pestañas de query). Las
 * conexiones, el tema, el idioma y el historial de queries se quedan.
 */
public final class ResetWorkspaceService {

    private final WorkspaceStateWriterSqliteRepository workspaceStateWriterSqliteRepository;
    private final QueryTabsWriterSqliteRepository queryTabsWriterSqliteRepository;

    private ResetWorkspaceService() {
        this.workspaceStateWriterSqliteRepository = WorkspaceStateWriterSqliteRepository.getInstance();
        this.queryTabsWriterSqliteRepository = QueryTabsWriterSqliteRepository.getInstance();
    }

    public static ResetWorkspaceService getInstance() {
        return new ResetWorkspaceService();
    }

    public ResetWorkspaceResultDto invoke(ResetWorkspaceDto resetWorkspaceDto) {
        int deletedStates = workspaceStateWriterSqliteRepository.deleteAllStates();
        int deletedQueryTabs = queryTabsWriterSqliteRepository.deleteAllQueryTabs();
        return ResetWorkspaceResultDto.fromPrimitives(Primitives.of(
            "deletedStates", deletedStates,
            "deletedQueryTabs", deletedQueryTabs
        ));
    }
}
