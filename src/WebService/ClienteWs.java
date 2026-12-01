package WebService;

import java.io.File;
import java.util.List;
import javax.xml.ws.Binding;
import javax.xml.ws.BindingProvider;
import javax.xml.ws.handler.Handler;

/**
 * Punto único para obtener los puertos del WebService con la firma y la URL ya configuradas.
 *
 * La configuración sale de pos.xml en el directorio de trabajo, igual que Settings. Otros proyectos
 * con otra forma de configurarse la pasan una vez con {@link #configurar(ConfigWs)}.
 */
public final class ClienteWs {

    private static ConfigWs config;

    private ClienteWs() {
    }

    public static synchronized void configurar(ConfigWs nueva) {
        config = nueva;
    }

    public static org.tempuri.PosSoap pos() {
        return preparar(new org.tempuri.Pos().getPosSoap(), "pos.asmx");
    }

    public static org.tempuri.SumacorteSoap sumacorte() {
        return preparar(new org.tempuri.Sumacorte().getSumacorteSoap(), "sumacorte.asmx");
    }

    /** Aplica URL y firma a cualquier puerto generado; útil para servicios que no tienen método propio arriba. */
    public static <T> T preparar(T puerto, String archivoAsmx) {
        ConfigWs c = configuracion();
        BindingProvider proveedor = (BindingProvider) puerto;

        if (c.urlBase != null) {
            proveedor.getRequestContext().put(BindingProvider.ENDPOINT_ADDRESS_PROPERTY, c.urlBase + "/" + archivoAsmx);
        }
        if (c.firmaHabilitada()) {
            Binding binding = proveedor.getBinding();
            List<Handler> cadena = binding.getHandlerChain();
            cadena.add(new FirmaHandler(c));
            binding.setHandlerChain(cadena);
        }
        return puerto;
    }

    private static synchronized ConfigWs configuracion() {
        if (config == null) {
            try {
                config = ConfigWs.cargar(new File(new File("").getAbsolutePath(), "pos.xml"));
            } catch (Exception e) {
                config = ConfigWs.vacia();
            }
        }
        return config;
    }
}
