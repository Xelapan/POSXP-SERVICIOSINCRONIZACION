package WebService;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Collections;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import javax.xml.crypto.NodeSetData;
import javax.xml.crypto.OctetStreamData;
import javax.xml.crypto.dsig.CanonicalizationMethod;
import javax.xml.crypto.dsig.TransformService;
import javax.xml.crypto.dsig.spec.C14NMethodParameterSpec;
import javax.xml.namespace.QName;
import javax.xml.ws.BindingProvider;
import javax.xml.ws.handler.MessageContext;
import javax.xml.ws.handler.soap.SOAPHandler;
import javax.xml.ws.handler.soap.SOAPMessageContext;
import org.w3c.dom.NamedNodeMap;
import org.w3c.dom.Node;

/**
 * Agrega a cada llamada saliente las cabeceras con que el WebService identifica a la aplicación:
 * X-App-Id, X-Timestamp, X-Nonce y X-Signature.
 *
 * Texto firmado: appId \n timestamp \n nonce \n servicio \n SHA256hex(cuerpo canónico)
 * Firma: Base64(HMAC-SHA256(secreto, texto))
 *
 * El hash se calcula sobre el XML en forma canónica (C14N exclusiva) y no sobre los bytes, porque
 * JAX-WS reescribe el mensaje al enviarlo (agrega la declaración XML, expande etiquetas vacías).
 * El servidor canoniza lo que recibe, así que ambos lados llegan al mismo hash.
 */
public class FirmaHandler implements SOAPHandler<SOAPMessageContext> {

    private final ConfigWs config;

    public FirmaHandler(ConfigWs config) {
        this.config = config;
    }

    @Override
    @SuppressWarnings("unchecked")
    public boolean handleMessage(SOAPMessageContext ctx) {
        Boolean saliente = (Boolean) ctx.get(MessageContext.MESSAGE_OUTBOUND_PROPERTY);
        if (saliente == null || !saliente || !config.firmaHabilitada()) {
            return true;
        }
        try {
            byte[] canonico = canonizar(ctx.getMessage().getSOAPPart().getDocumentElement());

            String ruta = new URL((String) ctx.get(BindingProvider.ENDPOINT_ADDRESS_PROPERTY)).getPath();
            String servicio = ruta.substring(ruta.lastIndexOf('/') + 1).replace(".asmx", "").toLowerCase();

            long ts = System.currentTimeMillis() / 1000;
            String nonce = UUID.randomUUID().toString().replace("-", "").substring(0, 16);
            String firma = calcularFirma(config.appId, config.secreto, ts, nonce, servicio, hashHex(canonico));

            Map<String, List<String>> cabeceras = (Map<String, List<String>>) ctx.get(MessageContext.HTTP_REQUEST_HEADERS);
            if (cabeceras == null) {
                cabeceras = new HashMap<String, List<String>>();
                ctx.put(MessageContext.HTTP_REQUEST_HEADERS, cabeceras);
            }
            cabeceras.put("X-App-Id", Collections.singletonList(config.appId));
            cabeceras.put("X-Timestamp", Collections.singletonList(String.valueOf(ts)));
            cabeceras.put("X-Nonce", Collections.singletonList(nonce));
            cabeceras.put("X-Signature", Collections.singletonList(firma));
        } catch (Exception e) {
            // Sin firma la llamada sale igual: un fallo aquí no debe detener el POS.
        }
        return true;
    }

    public static String calcularFirma(String appId, String secreto, long ts, String nonce,
            String servicio, String hashCuerpoHex) throws Exception {
        String texto = appId + "\n" + ts + "\n" + nonce + "\n" + servicio.toLowerCase() + "\n" + hashCuerpoHex;
        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec(secreto.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
        return Base64.getEncoder().encodeToString(mac.doFinal(texto.getBytes(StandardCharsets.UTF_8)));
    }

    public static String hashHex(byte[] datos) throws Exception {
        StringBuilder s = new StringBuilder();
        for (byte b : MessageDigest.getInstance("SHA-256").digest(datos)) {
            s.append(String.format("%02x", b));
        }
        return s.toString();
    }

    public static byte[] canonizar(Node raiz) throws Exception {
        TransformService c14n = TransformService.getInstance(CanonicalizationMethod.EXCLUSIVE, "DOM");
        c14n.init((C14NMethodParameterSpec) null);
        OctetStreamData salida = (OctetStreamData) c14n.transform(new ConjuntoDeNodos(raiz), null);

        InputStream in = salida.getOctetStream();
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        byte[] buffer = new byte[4096];
        int n;
        while ((n = in.read(buffer)) > 0) {
            bytes.write(buffer, 0, n);
        }
        return bytes.toByteArray();
    }

    // Árbol completo bajo la raíz, con atributos y declaraciones de espacios de nombres.
    private static class ConjuntoDeNodos implements NodeSetData {

        private final List<Node> nodos = new ArrayList<Node>();

        ConjuntoDeNodos(Node raiz) {
            agregar(raiz);
        }

        private void agregar(Node nodo) {
            nodos.add(nodo);
            NamedNodeMap atributos = nodo.getAttributes();
            if (atributos != null) {
                for (int i = 0; i < atributos.getLength(); i++) {
                    nodos.add(atributos.item(i));
                }
            }
            for (Node hijo = nodo.getFirstChild(); hijo != null; hijo = hijo.getNextSibling()) {
                agregar(hijo);
            }
        }

        @Override
        public Iterator iterator() {
            return nodos.iterator();
        }
    }

    @Override
    public boolean handleFault(SOAPMessageContext c) {
        return true;
    }

    @Override
    public void close(MessageContext c) {
    }

    @Override
    public Set<QName> getHeaders() {
        return null;
    }
}
