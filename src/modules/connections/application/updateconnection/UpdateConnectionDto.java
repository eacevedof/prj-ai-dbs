package modules.connections.application.updateconnection;

import java.util.Map;

import static modules.shared.domain.Primitives.getBool;
import static modules.shared.domain.Primitives.getInt;
import static modules.shared.domain.Primitives.getTrimmedString;
import static modules.shared.domain.Primitives.getUntrimmedString;

import modules.connections.domain.enums.TunnelFormKeyEnum;

public final class UpdateConnectionDto {

    private final String connectionUuid;
    private final boolean isPasswordChanged;
    private final String connectionName;
    private final String dbEngine;
    private final String host;
    private final int port;
    private final String userName;
    private final String userPassword;
    private final String databaseName;
    private final String colorHex;
    private final boolean isProduction;
    private final boolean sshEnabled;
    private final String sshHost;
    private final int sshPort;
    private final String sshUser;
    private final String sshPassword;
    private final String sshPrivateKeyPath;
    private final String sshPassphrase;
    private final boolean isSshSecretsChanged;
    private final boolean httpEnabled;
    private final String httpUrl;
    private final int httpTimeoutS;
    private final boolean isHttpUrlChanged;

    private UpdateConnectionDto(Map<String, Object> primitives) {
        this.connectionUuid = getTrimmedString(primitives.get("connectionUuid"));
        this.isPasswordChanged = getBool(primitives.get("isPasswordChanged"));
        this.connectionName = getTrimmedString(primitives.get("connectionName"));
        this.dbEngine = getTrimmedString(primitives.get("dbEngine"));
        this.host = getTrimmedString(primitives.get("host"));
        this.port = getInt(primitives.get("port"));
        this.userName = getTrimmedString(primitives.get("userName"));
        this.userPassword = getUntrimmedString(primitives.get("userPassword"));
        this.databaseName = getTrimmedString(primitives.get("databaseName"));
        this.colorHex = getTrimmedString(primitives.get("colorHex"));
        this.isProduction = getBool(primitives.get("isProduction"));
        this.sshEnabled = getBool(primitives.get(TunnelFormKeyEnum.SSH_ENABLED));
        this.sshHost = getTrimmedString(primitives.get(TunnelFormKeyEnum.SSH_HOST));
        this.sshPort = getInt(primitives.get(TunnelFormKeyEnum.SSH_PORT));
        this.sshUser = getTrimmedString(primitives.get(TunnelFormKeyEnum.SSH_USER));
        this.sshPassword = getUntrimmedString(primitives.get(TunnelFormKeyEnum.SSH_PASSWORD));
        this.sshPrivateKeyPath = getTrimmedString(primitives.get(TunnelFormKeyEnum.SSH_PRIVATE_KEY_PATH));
        this.sshPassphrase = getUntrimmedString(primitives.get(TunnelFormKeyEnum.SSH_PASSPHRASE));
        this.isSshSecretsChanged = !primitives.containsKey(TunnelFormKeyEnum.IS_SSH_SECRETS_CHANGED) || getBool(primitives.get(TunnelFormKeyEnum.IS_SSH_SECRETS_CHANGED));
        this.httpEnabled = getBool(primitives.get(TunnelFormKeyEnum.HTTP_ENABLED));
        this.httpUrl = getTrimmedString(primitives.get(TunnelFormKeyEnum.HTTP_URL));
        this.httpTimeoutS = getInt(primitives.get(TunnelFormKeyEnum.HTTP_TIMEOUT_S));
        this.isHttpUrlChanged = !primitives.containsKey(TunnelFormKeyEnum.IS_HTTP_URL_CHANGED) || getBool(primitives.get(TunnelFormKeyEnum.IS_HTTP_URL_CHANGED));
    }

    public static UpdateConnectionDto fromPrimitives(Map<String, Object> primitives) {
        return new UpdateConnectionDto(primitives);
    }

    public String getConnectionUuid() {
        return connectionUuid;
    }

    /**
     * false: la password del formulario se ignora y se conserva la guardada (el formulario no la muestra).
     */
    public boolean isPasswordChanged() {
        return isPasswordChanged;
    }

    public String getConnectionName() {
        return connectionName;
    }

    public String getDbEngine() {
        return dbEngine;
    }

    public String getHost() {
        return host;
    }

    public int getPort() {
        return port;
    }

    public String getUserName() {
        return userName;
    }

    public String getUserPassword() {
        return userPassword;
    }

    public String getDatabaseName() {
        return databaseName;
    }

    public String getColorHex() {
        return colorHex;
    }

    public boolean isProduction() {
        return isProduction;
    }

    public boolean isSshEnabled() {
        return sshEnabled;
    }

    public String getSshHost() {
        return sshHost;
    }

    public int getSshPort() {
        return sshPort;
    }

    public String getSshUser() {
        return sshUser;
    }

    public String getSshPassword() {
        return sshPassword;
    }

    public String getSshPrivateKeyPath() {
        return sshPrivateKeyPath;
    }

    public String getSshPassphrase() {
        return sshPassphrase;
    }

    /**
     * false: la password y la passphrase SSH del formulario se ignoran y se conservan las guardadas. Sin la clave (un alta) = true.
     */
    public boolean isSshSecretsChanged() {
        return isSshSecretsChanged;
    }

    public boolean isHttpEnabled() {
        return httpEnabled;
    }

    public String getHttpUrl() {
        return httpUrl;
    }

    public int getHttpTimeoutS() {
        return httpTimeoutS;
    }

    /**
     * false: la URL del tunel HTTP del formulario (lleva el token) se ignora y se conserva la guardada. Sin la clave (un alta) = true.
     */
    public boolean isHttpUrlChanged() {
        return isHttpUrlChanged;
    }
}
