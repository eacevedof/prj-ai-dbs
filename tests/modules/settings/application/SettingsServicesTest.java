package modules.settings.application;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import modules.shared.domain.Primitives;

import testcase.AbstractTestCase;

import modules.settings.domain.enums.SettingsKeyEnum;
import modules.settings.application.getsetting.GetSettingDto;
import modules.settings.application.savesetting.SaveSettingDto;
import modules.settings.application.getsetting.GetSettingService;
import modules.settings.application.savesetting.SaveSettingService;
import modules.settings.domain.exceptions.SettingsException;

/**
 * Las preferencias de la app (el tema, feature 37).
 */
final class SettingsServicesTest extends AbstractTestCase {

    @BeforeEach
    void bootDatabase() {
        bootFreshDatabase("SettingsServicesTest");
    }

    @Test
    void testThemeIsLightUntilSaved() {
        assertEquals(SettingsKeyEnum.THEME_LIGHT, getTheme());

        saveTheme(SettingsKeyEnum.THEME_DARK);
        assertEquals(SettingsKeyEnum.THEME_DARK, getTheme());

        saveTheme(SettingsKeyEnum.THEME_LIGHT);
        assertEquals(SettingsKeyEnum.THEME_LIGHT, getTheme());
    }

    @Test
    void testCopyOnSelectIsOnUntilTurnedOff() {
        assertEquals(SettingsKeyEnum.COPY_ON_SELECT_ON, getSetting(SettingsKeyEnum.COPY_ON_SELECT));

        saveSetting(SettingsKeyEnum.COPY_ON_SELECT, SettingsKeyEnum.COPY_ON_SELECT_OFF);
        assertEquals(SettingsKeyEnum.COPY_ON_SELECT_OFF, getSetting(SettingsKeyEnum.COPY_ON_SELECT));

        saveSetting(SettingsKeyEnum.COPY_ON_SELECT, SettingsKeyEnum.COPY_ON_SELECT_ON);
        assertEquals(SettingsKeyEnum.COPY_ON_SELECT_ON, getSetting(SettingsKeyEnum.COPY_ON_SELECT));

        assertThrows(SettingsException.class, () -> saveSetting(SettingsKeyEnum.COPY_ON_SELECT, "yes"));
    }

    @Test
    void testRejectsUnknownKeysAndValues() {
        assertThrows(SettingsException.class, () -> saveTheme("purple"));
        assertThrows(SettingsException.class, () -> SaveSettingService.getInstance().invoke(
            SaveSettingDto.fromPrimitives(Primitives.of("settingKey", "font", "settingValue", "x"))
        ));
    }

    private String getTheme() {
        return getSetting(SettingsKeyEnum.THEME);
    }

    private void saveTheme(String theme) {
        saveSetting(SettingsKeyEnum.THEME, theme);
    }

    private String getSetting(String settingKey) {
        return GetSettingService.getInstance().invoke(
            GetSettingDto.fromPrimitives(Primitives.of("settingKey", settingKey))
        ).getSettingValue();
    }

    private void saveSetting(String settingKey, String settingValue) {
        SaveSettingService.getInstance().invoke(
            SaveSettingDto.fromPrimitives(Primitives.of("settingKey", settingKey, "settingValue", settingValue))
        );
    }
}
