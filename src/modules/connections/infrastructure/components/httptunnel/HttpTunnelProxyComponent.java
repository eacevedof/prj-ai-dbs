package modules.connections.infrastructure.components.httptunnel;

import java.lang.reflect.InvocationHandler;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.sql.SQLFeatureNotSupportedException;

/**
 * Las interfaces de java.sql (Connection, Statement, ResultSet, ResultSetMetaData) del tunel HTTP como proxies
 * dinamicos: cada llamada va al metodo publico del mismo nombre de su handler (HttpTunnelSessionComponent y sus
 * handlers); lo que el handler no tiene lanza SQLFeatureNotSupportedException.
 */
public final class HttpTunnelProxyComponent {

    private HttpTunnelProxyComponent() {
    }

    public static HttpTunnelProxyComponent getInstance() {
        return new HttpTunnelProxyComponent();
    }

    @SuppressWarnings("unchecked")
    public <T> T getProxy(Class<T> jdbcInterface, Object handler) {
        return (T) Proxy.newProxyInstance(
            HttpTunnelProxyComponent.class.getClassLoader(),
            new Class<?>[]{jdbcInterface},
            new DispatchingHandler(handler)
        );
    }

    /**
     * Pasa cada llamada al metodo publico del mismo nombre y parametros del handler; si no lo tiene, no esta soportado.
     */
    private record DispatchingHandler(Object handler) implements InvocationHandler {

        @Override
        public Object invoke(Object proxy, Method method, Object[] args) throws Throwable {
            switch (method.getName()) {
                case "toString" -> {
                    if (method.getParameterCount() == 0) return "HttpTunnel" + handler.getClass().getSimpleName();
                }
                case "hashCode" -> {
                    if (method.getParameterCount() == 0) return System.identityHashCode(proxy);
                }
                case "equals" -> {
                    if (method.getParameterCount() == 1) return proxy == args[0];
                }
                default -> {
                }
            }
            Method handlerMethod;
            try {
                handlerMethod = handler.getClass().getMethod(method.getName(), method.getParameterTypes());
            }
            catch (NoSuchMethodException e) {
                throw new SQLFeatureNotSupportedException(HttpTunnelMessageFormatter.getInstance().getMessage(HttpTunnelMessageEnum.NOT_SUPPORTED_X, method.getName()));
            }
            try {
                handlerMethod.setAccessible(true);
                return handlerMethod.invoke(handler, args);
            }
            catch (InvocationTargetException e) {
                throw e.getCause();
            }
        }
    }
}
