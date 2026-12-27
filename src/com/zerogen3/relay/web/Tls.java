package com.zerogen3.relay.web;

import com.zerogen3.relay.model.Hex;
import com.zerogen3.relay.ui.I18n;
import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.math.BigInteger;
import java.security.KeyFactory;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.KeyStore;
import java.security.MessageDigest;
import java.security.PrivateKey;
import java.security.SecureRandom;
import java.security.cert.CertificateFactory;
import java.security.cert.X509Certificate;
import java.security.spec.PKCS8EncodedKeySpec;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import javax.net.ssl.KeyManagerFactory;
import javax.net.ssl.SSLContext;
import org.bouncycastle.asn1.x500.X500Name;
import org.bouncycastle.asn1.x509.BasicConstraints;
import org.bouncycastle.asn1.x509.ExtendedKeyUsage;
import org.bouncycastle.asn1.x509.Extension;
import org.bouncycastle.asn1.x509.GeneralName;
import org.bouncycastle.asn1.x509.GeneralNames;
import org.bouncycastle.asn1.x509.KeyPurposeId;
import org.bouncycastle.asn1.x509.KeyUsage;
import org.bouncycastle.cert.X509v3CertificateBuilder;
import org.bouncycastle.cert.jcajce.JcaX509ExtensionUtils;
import org.bouncycastle.cert.jcajce.JcaX509v3CertificateBuilder;
import org.bouncycastle.operator.ContentSigner;
import org.bouncycastle.operator.jcajce.JcaContentSignerBuilder;

/**
 * HTTPS du relais : autorité de certification propre au relais (10 ans) et certificat serveur signé
 * par elle (825 jours max, règle Apple), pour les adresses IP du relais. Génération par Bouncy
 * Castle (bcpkix), signature et TLS par les fournisseurs standard du système. Clés privées en
 * stockage privé, jamais exportées.
 */
public final class Tls {
  public static final long DAY = 24L * 3600 * 1000;
  public static final long CA_DAYS = 3650, LEAF_DAYS = 825, RENEW_BEFORE_DAYS = 30;
  static final String CA_KEY = "ca.key",
      CA_CRT = "ca.crt",
      LEAF_KEY = "srv.key",
      LEAF_CRT = "srv.crt";

  private final File dir;
  private final SecureRandom rnd = new SecureRandom();
  private X509Certificate ca, leaf;
  private PrivateKey caKey, leafKey;

  public Tls(File dir) {
    this.dir = dir;
    dir.mkdirs();
  }

  public synchronized X509Certificate ca() {
    return ca;
  }

  public synchronized X509Certificate leaf() {
    return leaf;
  }

  /**
   * Charge (ou crée) l'autorité, puis vérifie le certificat serveur : refait s'il manque, expire
   * bientôt ou ne couvre pas les adresses.
   */
  public synchronized String ensure(List<String> ips, long now) throws Exception {
    String note = "";
    if (!load()) {
      newCa(now);
      note = I18n.t("autorité créée", "authority created");
    }
    if (leaf == null || needsLeaf(ips, now)) {
      newLeaf(ips, now);
      note +=
          (note.length() > 0 ? ", " : "") + "certificat serveur refait (" + join(sanIps()) + ")";
    }
    return note;
  }

  /** Nouvelle autorité : l'ancien certificat installé sur l'iPhone ne sera plus reconnu. */
  public synchronized void regenerateCa(List<String> ips, long now) throws Exception {
    newCa(now);
    newLeaf(ips, now);
  }

  boolean needsLeaf(List<String> ips, long now) {
    if (leaf.getNotAfter().getTime() - now < RENEW_BEFORE_DAYS * DAY) {
      return true;
    }
    List<String> have = sanIps();
    for (String ip : ips) {
      if (!have.contains(ip)) {
        return true;
      }
    }
    try {
      leaf.verify(ca.getPublicKey());
    } catch (Exception e) {
      return true;
    } // signé par une autre autorité
    return false;
  }

  public synchronized List<String> sanIps() {
    List<String> l = new ArrayList<String>();
    try {
      if (leaf != null && leaf.getSubjectAlternativeNames() != null) {
        for (List<?> e : leaf.getSubjectAlternativeNames()) {
          if (((Integer) e.get(0)) == GeneralName.iPAddress) {
            l.add(String.valueOf(e.get(1)));
          }
        }
      }
    } catch (Exception ignored) {
    }
    return l;
  }

  private void newCa(long now) throws Exception {
    KeyPair kp = rsa();
    X500Name name =
        new X500Name(
            "CN=Zero Gen3 Relay CA " + Hex.of(rand(4)) + ",O=Zero Gen3 Relay (usage personnel)");
    JcaX509ExtensionUtils u = new JcaX509ExtensionUtils();
    X509v3CertificateBuilder b =
        new JcaX509v3CertificateBuilder(
            name,
            serial(),
            new Date(now - DAY),
            new Date(now + CA_DAYS * DAY),
            name,
            kp.getPublic());
    b.addExtension(Extension.basicConstraints, true, new BasicConstraints(0));
    b.addExtension(Extension.keyUsage, true, new KeyUsage(KeyUsage.keyCertSign | KeyUsage.cRLSign));
    b.addExtension(
        Extension.subjectKeyIdentifier, false, u.createSubjectKeyIdentifier(kp.getPublic()));
    ca = toCert(b.build(signer(kp.getPrivate())));
    caKey = kp.getPrivate();
    write(CA_KEY, caKey.getEncoded());
    write(CA_CRT, ca.getEncoded());
    leaf = null;
  }

  private void newLeaf(List<String> ips, long now) throws Exception {
    KeyPair kp = rsa();
    List<String> all = new ArrayList<String>(ips);
    if (!all.contains("127.0.0.1")) {
      all.add("127.0.0.1");
    }
    GeneralName[] san = new GeneralName[all.size() + 1];
    for (int i = 0; i < all.size(); i++) {
      san[i] = new GeneralName(GeneralName.iPAddress, all.get(i));
    }
    san[all.size()] = new GeneralName(GeneralName.dNSName, "localhost");
    JcaX509ExtensionUtils u = new JcaX509ExtensionUtils();
    X509v3CertificateBuilder b =
        new JcaX509v3CertificateBuilder(
            ca,
            serial(),
            new Date(now - DAY),
            new Date(
                Math.min(
                    now + (LEAF_DAYS - 1) * DAY,
                    ca.getNotAfter()
                        .getTime())), // 825 jours au total (règle Apple), jamais après la fin de
            // l'autorité
            new X500Name("CN=" + (ips.isEmpty() ? "127.0.0.1" : ips.get(0))),
            kp.getPublic());
    b.addExtension(Extension.basicConstraints, true, new BasicConstraints(false));
    b.addExtension(
        Extension.keyUsage,
        true,
        new KeyUsage(KeyUsage.digitalSignature | KeyUsage.keyEncipherment));
    b.addExtension(
        Extension.extendedKeyUsage, false, new ExtendedKeyUsage(KeyPurposeId.id_kp_serverAuth));
    b.addExtension(Extension.subjectAlternativeName, false, new GeneralNames(san));
    b.addExtension(
        Extension.subjectKeyIdentifier, false, u.createSubjectKeyIdentifier(kp.getPublic()));
    b.addExtension(Extension.authorityKeyIdentifier, false, u.createAuthorityKeyIdentifier(ca));
    leaf = toCert(b.build(signer(caKey)));
    leafKey = kp.getPrivate();
    write(LEAF_KEY, leafKey.getEncoded());
    write(LEAF_CRT, leaf.getEncoded());
  }

  private boolean load() {
    try {
      byte[] ck = read(CA_KEY), cc = read(CA_CRT);
      if (ck == null || cc == null) {
        return false;
      }
      caKey = KeyFactory.getInstance("RSA").generatePrivate(new PKCS8EncodedKeySpec(ck));
      ca = cert(cc);
      byte[] lk = read(LEAF_KEY), lc = read(LEAF_CRT);
      if (lk != null && lc != null) {
        leafKey = KeyFactory.getInstance("RSA").generatePrivate(new PKCS8EncodedKeySpec(lk));
        leaf = cert(lc);
      }
      return true;
    } catch (Exception e) {
      ca = null;
      caKey = null;
      leaf = null;
      leafKey = null;
      return false;
    }
  }

  /** Contexte TLS du serveur HTTPS (certificat serveur + autorité). */
  public synchronized SSLContext sslContext() throws Exception {
    KeyStore ks = KeyStore.getInstance(KeyStore.getDefaultType());
    ks.load(null, null);
    char[] pw = "relay".toCharArray(); // en mémoire seulement
    ks.setKeyEntry("srv", leafKey, pw, new java.security.cert.Certificate[] {leaf, ca});
    KeyManagerFactory kmf = KeyManagerFactory.getInstance(KeyManagerFactory.getDefaultAlgorithm());
    kmf.init(ks, pw);
    SSLContext c = SSLContext.getInstance("TLS");
    c.init(kmf.getKeyManagers(), null, rnd);
    return c;
  }

  /**
   * Empreinte SHA-256 du certificat de l'autorité, en groupes lisibles (vérification à
   * l'installation).
   */
  public synchronized String caFingerprint() {
    try {
      byte[] d = MessageDigest.getInstance("SHA-256").digest(ca.getEncoded());
      StringBuilder s = new StringBuilder();
      for (int i = 0; i < d.length; i++) {
        if (i > 0 && i % 2 == 0) {
          s.append(i % 8 == 0 ? "  " : " ");
        }
        s.append(String.format(Locale.ROOT, "%02X", d[i]));
      }
      return s.toString();
    } catch (Exception e) {
      return "?";
    }
  }

  public synchronized String caName() {
    return ca == null ? "" : ca.getSubjectX500Principal().getName();
  }

  /** Profil iOS (.mobileconfig) contenant le certificat de l'autorité. */
  public synchronized String mobileconfig() throws Exception {
    String b64 = org.bouncycastle.util.encoders.Base64.toBase64String(ca.getEncoded());
    String id =
        Hex.of(MessageDigest.getInstance("SHA-256").digest(ca.getEncoded())).substring(0, 32);
    String u1 = uuid(id, 0), u2 = uuid(id, 1);
    return "<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n"
        + "<!DOCTYPE plist PUBLIC \"-//Apple//DTD PLIST 1.0//EN\""
        + " \"http://www.apple.com/DTDs/PropertyList-1.0.dtd\">\n"
        + "<plist version=\"1.0\"><dict>\n"
        + "<key>PayloadContent</key><array><dict>\n"
        + "<key>PayloadCertificateFileName</key><string>zero-gen3-relay-ca.cer</string>\n"
        + "<key>PayloadContent</key><data>"
        + b64
        + "</data>\n"
        + "<key>PayloadDescription</key><string>"
        + I18n.t(
            "Autorité de certification du relais Zero Gen3",
            "Certificate authority of the Zero Gen3 relay")
        + "</string>\n"
        + "<key>PayloadDisplayName</key><string>"
        + xml(ca.getSubjectX500Principal().getName().replaceAll(",O=.*", "").replace("CN=", ""))
        + "</string>\n"
        + "<key>PayloadIdentifier</key><string>com.zerogen3.relay.ca."
        + id.substring(0, 12)
        + "</string>\n"
        + "<key>PayloadType</key><string>com.apple.security.root</string>\n"
        + "<key>PayloadUUID</key><string>"
        + u1
        + "</string>\n"
        + "<key>PayloadVersion</key><integer>1</integer>\n"
        + "</dict></array>\n"
        + "<key>PayloadDescription</key><string>"
        + I18n.t(
            "Permet à Safari de reconnaître la page HTTPS du relais Zero Gen3. À installer puis à"
                + " activer dans Réglages → Général → Informations → Réglages des certificats de"
                + " confiance.",
            "Lets Safari recognise the HTTPS page of the Zero Gen3 relay. Install it, then turn it"
                + " on in Settings → General → About → Certificate Trust Settings.")
        + "</string>\n"
        + "<key>PayloadDisplayName</key><string>Relais Zero Gen3</string>\n"
        + "<key>PayloadIdentifier</key><string>com.zerogen3.relay.profile."
        + id.substring(0, 12)
        + "</string>\n"
        + "<key>PayloadRemovalDisallowed</key><false/>\n"
        + "<key>PayloadType</key><string>Configuration</string>\n"
        + "<key>PayloadUUID</key><string>"
        + u2
        + "</string>\n"
        + "<key>PayloadVersion</key><integer>1</integer>\n"
        + "</dict></plist>\n";
  }

  // ---------- outils ----------
  private KeyPair rsa() throws Exception {
    KeyPairGenerator g = KeyPairGenerator.getInstance("RSA");
    g.initialize(2048, rnd);
    return g.generateKeyPair();
  }

  private ContentSigner signer(PrivateKey k) throws Exception {
    return new JcaContentSignerBuilder("SHA256withRSA").build(k);
  }

  private BigInteger serial() {
    byte[] b = rand(16);
    b[0] &= 0x7F;
    return new BigInteger(1, b).max(BigInteger.ONE);
  }

  private byte[] rand(int n) {
    byte[] b = new byte[n];
    rnd.nextBytes(b);
    return b;
  }

  private static X509Certificate toCert(org.bouncycastle.cert.X509CertificateHolder h)
      throws Exception {
    return cert(h.getEncoded());
  }

  static X509Certificate cert(byte[] der) throws Exception {
    return (X509Certificate)
        CertificateFactory.getInstance("X.509").generateCertificate(new ByteArrayInputStream(der));
  }

  private void write(String f, byte[] d) throws IOException {
    FileOutputStream o = new FileOutputStream(new File(dir, f));
    try {
      o.write(d);
    } finally {
      o.close();
    }
  }

  private byte[] read(String f) throws IOException {
    File x = new File(dir, f);
    if (!x.exists()) {
      return null;
    }
    FileInputStream in = new FileInputStream(x);
    try {
      byte[] b = new byte[(int) x.length()];
      int off = 0, n;
      while (off < b.length && (n = in.read(b, off, b.length - off)) > 0) {
        off += n;
      }
      return b;
    } finally {
      in.close();
    }
  }

  private static String uuid(String h, int k) {
    String x = (h + h).substring(k, k + 32);
    return (x.substring(0, 8)
            + "-"
            + x.substring(8, 12)
            + "-"
            + x.substring(12, 16)
            + "-"
            + x.substring(16, 20)
            + "-"
            + x.substring(20, 32))
        .toUpperCase(Locale.ROOT);
  }

  private static String xml(String s) {
    return s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
  }

  private static String join(List<String> l) {
    StringBuilder s = new StringBuilder();
    for (String x : l) {
      if (s.length() > 0) {
        s.append(", ");
      }
      s.append(x);
    }
    return s.toString();
  }

  public static List<String> list(String... a) {
    return new ArrayList<String>(Arrays.asList(a));
  }
}
