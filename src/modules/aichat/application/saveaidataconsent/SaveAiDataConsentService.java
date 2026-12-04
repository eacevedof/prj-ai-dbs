package modules.aichat.application.saveaidataconsent;

import modules.shared.domain.Primitives;
import modules.shared.infrastructure.components.date.DateTimer;

import modules.aichat.infrastructure.repositories.AiConfigWriterSqliteRepository;

/**
 * Guarda el consentimiento de envio de datos a OpenAI (la primera vez que la IA va a consultar algo).
 */
public final class SaveAiDataConsentService {

    private final DateTimer dateTimer;
    private final AiConfigWriterSqliteRepository aiConfigWriterSqliteRepository;

    private SaveAiDataConsentService() {
        this.dateTimer = DateTimer.getInstance();
        this.aiConfigWriterSqliteRepository = AiConfigWriterSqliteRepository.getInstance();
    }

    public static SaveAiDataConsentService getInstance() {
        return new SaveAiDataConsentService();
    }

    public SaveAiDataConsentResultDto invoke(SaveAiDataConsentDto saveAiDataConsentDto) {
        aiConfigWriterSqliteRepository.saveDataConsent(saveAiDataConsentDto.isDataConsent(), dateTimer.getNowDt());
        return SaveAiDataConsentResultDto.fromPrimitives(Primitives.of());
    }
}
