package WebService;

import java.io.File;
import java.util.HashMap;
import java.util.Map;
import javax.xml.parsers.DocumentBuilderFactory;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.NodeList;

/**
 * Datos de conexión al WebService leídos de pos.xml (mismo formato property/key/value que usa Settings).
 *
 * wsAppId    identificador de la aplicación ante el servicio
 * wsSecreto  secreto de la aplicación; nunca se envía, solo firma las llamadas
 * wsUrl      base del servicio (por ejemplo http://ws.xelapan.net); si falta, se usa la URL del WSDL
 *
 * Sin wsAppId o sin wsSecreto las llamadas salen sin firmar, igual que antes.
 */
public class ConfigWs {

    public final String appId;
    public final String secreto;
    public final String urlBase;

    public ConfigWs(String appId, String secreto, String urlBase) {
        this.appId = vacioANulo(appId);
        this.secreto = vacioANulo(secreto);
        this.urlBase = urlBase == null || urlBase.trim().isEmpty() ? null : urlBase.trim().replaceAll("/+$", "");
    }

    public static ConfigWs vacia() {
        return new ConfigWs(null, null, null);
    }

    public boolean firmaHabilitada() {
        return appId != null && secreto != null;
    }

    public static ConfigWs cargar(File posXml) throws Exception {
        Map<String, String> valores = new HashMap<String, String>();
        Document doc = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(posXml);
        NodeList props = doc.getDocumentElement().getElementsByTagName("property");
        for (int i = 0; i < props.getLength(); i++) {
            Element p = (Element) props.item(i);
            NodeList clave = p.getElementsByTagName("key");
            NodeList valor = p.getElementsByTagName("value");
            if (clave.getLength() > 0 && valor.getLength() > 0) {
                valores.put(clave.item(0).getTextContent().trim().toUpperCase(), valor.item(0).getTextContent().trim());
            }
        }
        return new ConfigWs(valores.get("WSAPPID"), valores.get("WSSECRETO"), valores.get("WSURL"));
    }

    private static String vacioANulo(String s) {
        return s == null || s.trim().isEmpty() ? null : s.trim();
    }
}
