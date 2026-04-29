package eus.eguraldia.krona;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.net.URI;
import java.net.URISyntaxException;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import javax.xml.XMLConstants;
import javax.xml.parsers.DocumentBuilder;
import javax.xml.parsers.DocumentBuilderFactory;
import javax.xml.transform.OutputKeys;
import javax.xml.transform.Transformer;
import javax.xml.transform.TransformerFactory;
import javax.xml.transform.dom.DOMSource;
import javax.xml.transform.stream.StreamResult;
import javax.xml.xpath.XPath;
import javax.xml.xpath.XPathConstants;
import javax.xml.xpath.XPathFactory;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;

public final class EguraldiaKrona {

    private static final String AEMET_URL =
            "https://www.aemet.es/xml/municipios/localidad_20076.xml";
    private static final DateTimeFormatter DATA_FORMATUA =
            DateTimeFormatter.ofPattern("yyyy-MM-dd");
    private static final DateTimeFormatter ORDU_FORMATUA =
            DateTimeFormatter.ofPattern("yyyy-MM-dd_HHmmss");
    private static final int GORDEKO_EGUN_KOPURUA = 4; 
    private static final String[] LABURPENERAKO_ALDIAK = {
        "12-18", "12-24", "00-24", "06-12", "18-24", "00-12", "00-06"
    };
    private static final Map<String, String> ZERU_EGOERAREN_KODEAK = Map.ofEntries(
            Map.entry("11", "Oskarbi"),
            Map.entry("12", "Hodei gutxi"),
            Map.entry("13", "Hodei-tarteak"),
            Map.entry("14", "Hodeitsu"),
            Map.entry("15", "Oso hodeitsu"),
            Map.entry("16", "Estalia"),
            Map.entry("17", "Hodei altuak"),
            Map.entry("23", "Hodei-tarteak eta euri txikia"),
            Map.entry("24", "Hodeitsu, euri txikiarekin"),
            Map.entry("25", "Oso hodeitsu, euri txikiarekin"),
            Map.entry("26", "Estalia, euri txikiarekin"),
            Map.entry("33", "Hodei-tarteak eta elur txikia"),
            Map.entry("34", "Hodeitsu, elur txikiarekin"),
            Map.entry("35", "Oso hodeitsu, elur txikiarekin"),
            Map.entry("36", "Estalia, elur txikiarekin"),
            Map.entry("43", "Hodei-tarteak eta euria"),
            Map.entry("44", "Hodeitsu, euriarekin"),
            Map.entry("45", "Oso hodeitsu, euriarekin"),
            Map.entry("46", "Estalia, euriarekin"),
            Map.entry("51", "Hodei-tarteak eta ekaitza"),
            Map.entry("52", "Hodeitsu, ekaitzarekin"),
            Map.entry("53", "Oso hodeitsu, ekaitzarekin"),
            Map.entry("54", "Estalia, ekaitzarekin"),
            Map.entry("61", "Laino tarteak ekaitz eta euri arinekin"),
            Map.entry("63", "Hodei-tarteak eta elurra"),
            Map.entry("64", "Hodeitsu, elurrarekin"),
            Map.entry("65", "Oso hodeitsu, elurrarekin"),
            Map.entry("66", "Estalia, elurrarekin"),
            Map.entry("71", "Hodei-tarteak, euria eta ekaitza"),
            Map.entry("72", "Hodeitsu, euria eta ekaitzarekin"),
            Map.entry("73", "Oso hodeitsu, euria eta ekaitzarekin"),
            Map.entry("74", "Estalia, euria eta ekaitzarekin"),
            Map.entry("81", "Lainoa"),
            Map.entry("82", "Behelainoa"),
            Map.entry("83", "Kalima")
    );
    private EguraldiaKrona() {
    }

    public static void main(String[] args) {
        try {
            exekutatu();
            System.out.println("Eguraldi prozesua ondo amaitu da.");
        } catch (Exception salbuespena) {
            System.err.println("Errorea eguraldi prozesua exekutatzean: "
                    + salbuespena.getMessage());
            salbuespena.printStackTrace();
            System.exit(1);
        }
    }

    private static void exekutatu() throws Exception {
        Path erroKarpeta = erroKarpetaLortu();
        Path jatorrizkoenKarpeta = erroKarpeta.resolve(Paths.get("datuak", "jatorrizkoak"));
        Path irteerenKarpeta = erroKarpeta.resolve(Paths.get("datuak", "irteerak"));

        karpetakPrestatu(jatorrizkoenKarpeta, irteerenKarpeta);

        byte[] xmlJatorrizkoa = xmlaJaitsi();
        LocalDate gaur = LocalDate.now();
        LocalDateTime orain = LocalDateTime.now();

        Path jatorrizkoXmlarenBidea = jatorrizkoenKarpeta.resolve(
                "aemet_jatorrizkoa_" + ORDU_FORMATUA.format(orain) + ".xml");
        Files.write(jatorrizkoXmlarenBidea, xmlJatorrizkoa);

        Document jatorrizkoDokumentua = xmlaDokumentuBihurtu(xmlJatorrizkoa);
        List<EguraldiEguna> egunak = eguraldiEgunakAtera(jatorrizkoDokumentua, gaur);
        Document irteerakoDokumentua = irteerakoXmlaSortu(jatorrizkoDokumentua, egunak, orain);

        Path irteerakoXmlarenBidea = irteerenKarpeta.resolve(
                "eguraldia_" + DATA_FORMATUA.format(gaur) + ".xml");
        xmlaGorde(irteerakoDokumentua, irteerakoXmlarenBidea);

        System.out.println("Jatorrizko XML-a hemen gorde da: " + jatorrizkoXmlarenBidea);
        System.out.println("Irteerako XML-a hemen gorde da: " + irteerakoXmlarenBidea);
    }

    private static Path erroKarpetaLortu() throws URISyntaxException {
        Path kokapena = Paths.get(
                EguraldiaKrona.class.getProtectionDomain().getCodeSource()
                        .getLocation().toURI())
                .toAbsolutePath()
                .normalize();

        if (Files.isRegularFile(kokapena)) {
            Path gurasoa = kokapena.getParent();
            if (gurasoa != null && gurasoa.getFileName() != null
                    && "banaketa".equalsIgnoreCase(gurasoa.getFileName().toString())) {
                return gurasoa.getParent();
            }
            return gurasoa;
        }

        if (kokapena.getFileName() != null
                && "konpilatua".equalsIgnoreCase(kokapena.getFileName().toString())) {
            return kokapena.getParent();
        }

        return kokapena;
    }

    private static void karpetakPrestatu(Path... karpetak) throws IOException {
        for (Path karpeta : karpetak) {
            Files.createDirectories(karpeta);
        }
    }

    private static byte[] xmlaJaitsi() throws IOException, InterruptedException {
        HttpClient bezeroa = HttpClient.newHttpClient();
        HttpRequest eskaera = HttpRequest.newBuilder()
                .uri(URI.create(AEMET_URL))
                .GET()
                .build();

        HttpResponse<byte[]> erantzuna = bezeroa.send(
                eskaera, HttpResponse.BodyHandlers.ofByteArray());

        if (erantzuna.statusCode() != 200) {
            throw new IOException("AEMET-etik XML-a jaisteak huts egin du. HTTP kodea: "
                    + erantzuna.statusCode());
        }

        return erantzuna.body();
    }

    private static Document xmlaDokumentuBihurtu(byte[] xmla) throws Exception {
        DocumentBuilderFactory fabrika = DocumentBuilderFactory.newInstance();
        fabrika.setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true);
        fabrika.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
        fabrika.setFeature("http://xml.org/sax/features/external-general-entities", false);
        fabrika.setFeature("http://xml.org/sax/features/external-parameter-entities", false);
        fabrika.setXIncludeAware(false);
        fabrika.setExpandEntityReferences(false);

        DocumentBuilder eraikitzailea = fabrika.newDocumentBuilder();
        return eraikitzailea.parse(new ByteArrayInputStream(xmla));
    }

    private static List<EguraldiEguna> eguraldiEgunakAtera(Document dokumentua, LocalDate gaur)
            throws Exception {
        XPath xpath = XPathFactory.newInstance().newXPath();
        NodeList nodoak = (NodeList) xpath.evaluate(
                "/root/prediccion/dia[position() <= " + GORDEKO_EGUN_KOPURUA + "]",
                dokumentua,
                XPathConstants.NODESET);

        if (nodoak == null || nodoak.getLength() == 0) {
            throw new IllegalStateException("Ez da eguraldi egun bakar bat ere aurkitu.");
        }

        List<EguraldiEguna> egunak = new ArrayList<>();
        for (int i = 0; i < nodoak.getLength(); i++) {
            Element egunNodoa = (Element) nodoak.item(i);
            egunak.add(eguraldiEgunaSortu(xpath, egunNodoa, gaur));
        }

        return egunak;
    }

    private static EguraldiEguna eguraldiEgunaSortu(
            XPath xpath, Element egunNodoa, LocalDate gaur)
            throws Exception {
        String data = garbitu(egunNodoa.getAttribute("fecha"));
        String astekoEguna = astekoEgunaEuskaraz(data);
        boolean gaurDa = !data.isBlank() && gaur.equals(LocalDate.parse(data, DATA_FORMATUA));
        String zeruEgoeraKodea = lehenTestuEzHutsa(
                xpath, egunNodoa, "estado_cielo", LABURPENERAKO_ALDIAK);
        String zeruEgoeraDeskribapena = lehenAtributuEzHutsa(
                xpath, egunNodoa, "estado_cielo", "descripcion", LABURPENERAKO_ALDIAK);
        String zeruEgoeraTestua = zeruEgoeraEuskaraz(zeruEgoeraKodea, zeruEgoeraDeskribapena);
        String prezipitazioProbabilitatea = lehenTestuEzHutsa(
                xpath, egunNodoa, "prob_precipitacion", LABURPENERAKO_ALDIAK);
        String tenperaturaMaximoa = balioBakarraLortu(xpath, egunNodoa, "temperatura/maxima");
        String tenperaturaMinimoa = balioBakarraLortu(xpath, egunNodoa, "temperatura/minima");
        List<EguraldiTartea> xehetasunak = gaurDa
                ? gaurkoXehetasunakSortu(xpath, egunNodoa)
                : List.of();

        return new EguraldiEguna(
                data,
                astekoEguna,
                zeruEgoeraKodea,
                zeruEgoeraTestua,
                tenperaturaMinimoa,
                tenperaturaMaximoa,
                prezipitazioProbabilitatea,
                xehetasunak);
    }

    private static Document irteerakoXmlaSortu(
            Document jatorrizkoDokumentua,
            List<EguraldiEguna> egunak,
            LocalDateTime sortzeUneA) throws Exception {
        XPath xpath = XPathFactory.newInstance().newXPath();
        DocumentBuilderFactory fabrika = DocumentBuilderFactory.newInstance();
        DocumentBuilder eraikitzailea = fabrika.newDocumentBuilder();
        Document dokumentua = eraikitzailea.newDocument();

        Element erroa = dokumentua.createElement("eguraldia");
        erroa.setAttribute("sortzeData", sortzeUneA.toString());
        dokumentua.appendChild(erroa);

        testuElementuaGehitu(dokumentua, erroa, "udalerria",
                balioBakarraLortu(xpath, jatorrizkoDokumentua, "/root/nombre"));
        testuElementuaGehitu(dokumentua, erroa, "probintzia",
                balioBakarraLortu(xpath, jatorrizkoDokumentua, "/root/provincia"));
        testuElementuaGehitu(dokumentua, erroa, "iturria", AEMET_URL);

        Element iragarpena = dokumentua.createElement("iragarpena");
        erroa.appendChild(iragarpena);

        for (EguraldiEguna eguna : egunak) {
            Element egunElementua = dokumentua.createElement("eguna");
            egunElementua.setAttribute("data", eguna.data());
            iragarpena.appendChild(egunElementua);

            testuElementuaGehitu(dokumentua, egunElementua, "astekoEguna", eguna.astekoEguna());
            testuElementuAtributudunaGehitu(
                    dokumentua,
                    egunElementua,
                    "zeruEgoera",
                    eguna.zeruEgoeraKodea(),
                    "textua",
                    eguna.zeruEgoeraTestua());
            testuElementuaGehitu(dokumentua, egunElementua, "tenperaturaMinimoa",
                    eguna.tenperaturaMinimoa());
            testuElementuaGehitu(dokumentua, egunElementua, "tenperaturaMaximoa",
                    eguna.tenperaturaMaximoa());
            testuElementuaGehitu(dokumentua, egunElementua, "prezipitazioProbabilitatea",
                    eguna.prezipitazioProbabilitatea());

            if (!eguna.xehetasunak().isEmpty()) {
                Element xehetasunak = dokumentua.createElement("xehetasunak");
                egunElementua.appendChild(xehetasunak);

                for (EguraldiTartea tartea : eguna.xehetasunak()) {
                    Element tarteElementua = dokumentua.createElement("tartea");
                    tarteElementua.setAttribute("aldia", tartea.aldia());
                    xehetasunak.appendChild(tarteElementua);

                    testuElementuaGehitu(dokumentua, tarteElementua, "ordua", tartea.ordua());
                    testuElementuaGehitu(
                            dokumentua, tarteElementua, "tenperatura", tartea.tenperatura());
                    testuElementuAtributudunaGehitu(
                            dokumentua,
                            tarteElementua,
                            "zeruEgoera",
                            tartea.zeruEgoeraKodea(),
                            "textua",
                            tartea.zeruEgoeraTestua());
                }
            }
        }

        return dokumentua;
    }

    private static void testuElementuaGehitu(
            Document dokumentua, Element gurasoa, String etiketa, String balioa) {
        Element elementua = dokumentua.createElement(etiketa);
        elementua.setTextContent(balioa == null ? "" : balioa);
        gurasoa.appendChild(elementua);
    }

    private static void testuElementuAtributudunaGehitu(
            Document dokumentua,
            Element gurasoa,
            String etiketa,
            String balioa,
            String atributua,
            String atributuBalioa) {
        Element elementua = dokumentua.createElement(etiketa);
        elementua.setTextContent(balioa == null ? "" : balioa);
        elementua.setAttribute(atributua, atributuBalioa == null ? "" : atributuBalioa);
        gurasoa.appendChild(elementua);
    }

    private static String balioBakarraLortu(XPath xpath, Node testuingurua, String adierazpena)
            throws Exception {
        return garbitu(xpath.evaluate("string(" + adierazpena + ")", testuingurua));
    }

    private static String lehenTestuEzHutsa(XPath xpath, Node testuingurua, String etiketa)
            throws Exception {
        return lehenTestuEzHutsa(xpath, testuingurua, etiketa, LABURPENERAKO_ALDIAK);
    }

    private static String lehenTestuEzHutsa(
            XPath xpath, Node testuingurua, String etiketa, String[] aldiak)
            throws Exception {
        for (String aldia : aldiak) {
            String balioa = balioBakarraLortu(
                    xpath, testuingurua, etiketa + "[@periodo='" + aldia + "']");
            if (!balioa.isBlank()) {
                return balioa;
            }
        }

        return balioBakarraLortu(xpath, testuingurua, etiketa);
    }

    private static String lehenAtributuEzHutsa(
            XPath xpath, Node testuingurua, String etiketa, String atributua) throws Exception {
        return lehenAtributuEzHutsa(xpath, testuingurua, etiketa, atributua, LABURPENERAKO_ALDIAK);
    }

    private static String lehenAtributuEzHutsa(
            XPath xpath, Node testuingurua, String etiketa, String atributua, String[] aldiak)
            throws Exception {
        for (String aldia : aldiak) {
            String balioa = balioBakarraLortu(
                    xpath,
                    testuingurua,
                    etiketa + "[@periodo='" + aldia + "']/@" + atributua);
            if (!balioa.isBlank()) {
                return balioa;
            }
        }

        return balioBakarraLortu(xpath, testuingurua, etiketa + "[1]/@" + atributua);
    }

    private static void xmlaGorde(Document dokumentua, Path helmuga) throws Exception {
        TransformerFactory fabrika = TransformerFactory.newInstance();
        fabrika.setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true);
        Transformer eraldatzailea = fabrika.newTransformer();
        eraldatzailea.setOutputProperty(OutputKeys.ENCODING, "UTF-8");
        eraldatzailea.setOutputProperty(OutputKeys.INDENT, "yes");
        eraldatzailea.setOutputProperty(OutputKeys.METHOD, "xml");
        eraldatzailea.setOutputProperty("{http://xml.apache.org/xslt}indent-amount", "2");
        eraldatzailea.transform(new DOMSource(dokumentua), new StreamResult(helmuga.toFile()));
    }

    private static String astekoEgunaEuskaraz(String dataTestua) {
        if (dataTestua == null || dataTestua.isBlank()) {
            return "";
        }

        DayOfWeek astekoEguna = LocalDate.parse(dataTestua, DATA_FORMATUA).getDayOfWeek();
        return switch (astekoEguna) {
            case MONDAY -> "Astelehena";
            case TUESDAY -> "Asteartea";
            case WEDNESDAY -> "Asteazkena";
            case THURSDAY -> "Osteguna";
            case FRIDAY -> "Ostirala";
            case SATURDAY -> "Larunbata";
            case SUNDAY -> "Igandea";
        };
    }

    private static List<EguraldiTartea> gaurkoXehetasunakSortu(XPath xpath, Element egunNodoa)
            throws Exception {
        NodeList egoeraNodoak = (NodeList) xpath.evaluate(
                "estado_cielo[@periodo and normalize-space(text()) != '']",
                egunNodoa,
                XPathConstants.NODESET);
        List<EguraldiTartea> xehetasunak = new ArrayList<>();

        for (int i = 0; i < egoeraNodoak.getLength(); i++) {
            Element egoeraNodoa = (Element) egoeraNodoak.item(i);
            String aldia = garbitu(egoeraNodoa.getAttribute("periodo"));
            if (aldia.isBlank()) {
                continue;
            }

            String kodea = garbitu(egoeraNodoa.getTextContent());
            String deskribapena = garbitu(egoeraNodoa.getAttribute("descripcion"));
            TenperaturaTartea tenperaturaTartea = tarterakoTenperaturaLortu(xpath, egunNodoa, aldia);
            xehetasunak.add(new EguraldiTartea(
                    aldia,
                    tenperaturaTartea.ordua(),
                    tenperaturaTartea.tenperatura(),
                    kodea,
                    zeruEgoeraEuskaraz(kodea, deskribapena)));
        }

        return xehetasunikZehatzenakBakarrik(xehetasunak);
    }

    private static TenperaturaTartea tarterakoTenperaturaLortu(
            XPath xpath, Element egunNodoa, String aldia) throws Exception {
        int hasiera = aldiHasieraOrduaLortu(aldia);
        int amaiera = aldiAmaieraOrduaLortu(aldia);
        double erdialdea = (hasiera + amaiera) / 2.0;
        NodeList tenperaturaNodoak = (NodeList) xpath.evaluate(
                "temperatura/dato[@hora and normalize-space(text()) != '']",
                egunNodoa,
                XPathConstants.NODESET);

        String aukeratutakoOrdua = "";
        String aukeratutakoTenperatura = "";
        double distantziarikOnena = Double.MAX_VALUE;
        boolean barruanAukeratuta = false;

        for (int i = 0; i < tenperaturaNodoak.getLength(); i++) {
            Element tenperaturaNodoa = (Element) tenperaturaNodoak.item(i);
            String ordua = garbitu(tenperaturaNodoa.getAttribute("hora"));
            String tenperatura = garbitu(tenperaturaNodoa.getTextContent());
            if (ordua.isBlank() || tenperatura.isBlank()) {
                continue;
            }

            int orduaZenbakitan;
            try {
                orduaZenbakitan = Integer.parseInt(ordua);
            } catch (NumberFormatException salbuespena) {
                continue;
            }

            boolean barruan = orduaZenbakitan >= hasiera && orduaZenbakitan <= amaiera;
            double distantzia = Math.abs(orduaZenbakitan - erdialdea);

            if ((barruan && !barruanAukeratuta)
                    || (barruan == barruanAukeratuta && distantzia < distantziarikOnena)) {
                barruanAukeratuta = barruan;
                distantziarikOnena = distantzia;
                aukeratutakoOrdua = orduaFormatudun(ordua);
                aukeratutakoTenperatura = tenperatura;
            }
        }

        return new TenperaturaTartea(aukeratutakoOrdua, aukeratutakoTenperatura);
    }

    private static int aldiHasieraOrduaLortu(String aldia) {
        return aldiarenMugaLortu(aldia, 0);
    }

    private static int aldiAmaieraOrduaLortu(String aldia) {
        return aldiarenMugaLortu(aldia, 1);
    }

    private static int aldiarenIraupenaLortu(String aldia) {
        int hasiera = aldiHasieraOrduaLortu(aldia);
        int amaiera = aldiAmaieraOrduaLortu(aldia);
        return Math.max(amaiera - hasiera, 0);
    }

    private static int aldiarenMugaLortu(String aldia, int indizea) {
        String testua = garbitu(aldia);
        if (!testua.contains("-")) {
            return 0;
        }

        String[] zatiak = testua.split("-", 2);
        if (zatiak.length != 2) {
            return 0;
        }

        try {
            return Integer.parseInt(garbitu(zatiak[indizea]));
        } catch (NumberFormatException salbuespena) {
            return 0;
        }
    }

    private static String orduaFormatudun(String ordua) {
        String testua = garbitu(ordua);
        if (testua.isBlank()) {
            return "";
        }

        try {
            return String.format(Locale.ROOT, "%02d:00", Integer.parseInt(testua));
        } catch (NumberFormatException salbuespena) {
            return testua;
        }
    }

    private static String zeruEgoeraEuskaraz(String jatorrizkoKodea, String jatorrizkoDeskribapena) {
        String kodea = zeruEgoerarenKodeaGarbitu(jatorrizkoKodea);
        if (!kodea.isBlank()) {
            String itzulpena = ZERU_EGOERAREN_KODEAK.get(kodea);
            if (itzulpena != null) {
                return itzulpena;
            }
        }

        return lehenHarriaMaiuskulaz(garbitu(jatorrizkoDeskribapena));
    }

    private static List<EguraldiTartea> xehetasunikZehatzenakBakarrik(
            List<EguraldiTartea> xehetasunak) {
        if (xehetasunak.isEmpty()) {
            return xehetasunak;
        }

        int aldiaMotzena = Integer.MAX_VALUE;
        for (EguraldiTartea tartea : xehetasunak) {
            int iraupena = aldiarenIraupenaLortu(tartea.aldia());
            if (iraupena > 0 && iraupena < aldiaMotzena) {
                aldiaMotzena = iraupena;
            }
        }

        List<EguraldiTartea> emaitza = new ArrayList<>();
        for (EguraldiTartea tartea : xehetasunak) {
            int iraupena = aldiarenIraupenaLortu(tartea.aldia());
            if (aldiaMotzena == Integer.MAX_VALUE || iraupena == aldiaMotzena) {
                emaitza.add(tartea);
            }
        }

        emaitza.sort((ezkerra, eskuina) -> {
            int hasieraKonparazioa = Integer.compare(
                    aldiHasieraOrduaLortu(ezkerra.aldia()),
                    aldiHasieraOrduaLortu(eskuina.aldia()));
            if (hasieraKonparazioa != 0) {
                return hasieraKonparazioa;
            }

            return Integer.compare(
                    aldiAmaieraOrduaLortu(ezkerra.aldia()),
                    aldiAmaieraOrduaLortu(eskuina.aldia()));
        });
        return emaitza;
    }

    private static String zeruEgoerarenKodeaGarbitu(String jatorrizkoBalioa) {
        String balioa = garbitu(jatorrizkoBalioa);
        if (balioa.isBlank()) {
            return "";
        }

        StringBuilder kodea = new StringBuilder();
        for (int i = 0; i < balioa.length(); i++) {
            char karakterea = balioa.charAt(i);
            if (Character.isDigit(karakterea)) {
                kodea.append(karakterea);
            }
        }
        return kodea.toString();
    }

    private static String lehenHarriaMaiuskulaz(String testua) {
        if (testua == null || testua.isBlank()) {
            return "";
        }

        return testua.substring(0, 1).toUpperCase(Locale.ROOT) + testua.substring(1);
    }

    private static String garbitu(String balioa) {
        return balioa == null ? "" : balioa.trim();
    }

    private record TenperaturaTartea(String ordua, String tenperatura) {
    }
}
