import com.hernandez.carlauncher.Elm327;
import com.hernandez.carlauncher.RadioMeta;
import com.hernandez.carlauncher.WazeMeta;

import java.util.List;

/** Pruebas mínimas de la lógica compartida. */
public final class LogicTest {

    private static int ok;
    private static int fail;

    public static void main(String[] args) {
        testRadio();
        testElm();
        testWaze();
        System.out.println();
        System.out.println((fail == 0 ? "OK" : "FALLOS") + ": " + ok + " correctas, "
                + fail + " fallidas");
        if (fail > 0) System.exit(1);
    }

    private static void testRadio() {
        eq("FM con MHz", 99.9, RadioMeta.findFrequency("La Mega 99.9 MHz"));
        eq("FM sin sigla", 101.5, RadioMeta.findFrequency("101,5"));
        eq("FM fuera de rango", -1, RadioMeta.findFrequency("120.5 FM"));
        eq("AM", 810, RadioMeta.findFrequency("Caracol 810 AM"));
        eq("AM kHz", 1010, RadioMeta.findFrequency("1010 kHz"));
        eq("nombre", "La Mega", RadioMeta.cleanName("La Mega 99.9 FM"));
        eq("nombre solo frecuencia", "", RadioMeta.cleanName("101.5 MHz"));
        eq("paso FM", 99.9, RadioMeta.step(99.8, 1));
        eq("fin FM", 87.5, RadioMeta.step(108.0, 1));
        eq("inicio FM", 108.0, RadioMeta.step(87.5, -1));
        eq("paso AM", 820.0, RadioMeta.step(810, 1));
        eq("banda", "FM", RadioMeta.band(99.9));
        check("parece radio", RadioMeta.looksLikeRadio("com.android.fmradio", "FM Radio"));
        check("no parece radio", !RadioMeta.looksLikeRadio("com.waze", "Waze"));
        eq("HCN FM kHz", 99.9, RadioMeta.hcnFrequency(99900));
        eq("HCN FM 10 kHz", 99.9, RadioMeta.hcnFrequency(9990));
        eq("HCN AM", 810.0, RadioMeta.hcnFrequency(810));
        eq("HCN inválido", -1.0, RadioMeta.hcnFrequency(123));
        check("HCN válido", RadioMeta.isHcnRawValid(99900));
        check("HCN AM válido", RadioMeta.isHcnRawValid(810));
        check("HCN inválido falso", !RadioMeta.isHcnRawValid(0));
    }

    private static void testElm() {
        int[] rpm = Elm327.parsePid("SEARCHING...\r41 0C 1A F8\r\r>", Elm327.PID_RPM);
        check("rpm bytes", rpm != null && rpm.length >= 2);
        eq("rpm", 1726.0, Elm327.rpm(rpm));
        int[] rpm2 = Elm327.parsePid("410C0000", Elm327.PID_RPM);
        eq("rpm cero", 0.0, Elm327.rpm(rpm2));
        int[] speed = Elm327.parsePid("41 0D 32\r>", Elm327.PID_SPEED);
        eq("velocidad", 50.0, Elm327.speed(speed));
        int[] coolant = Elm327.parsePid("41 05 78\r>", Elm327.PID_COOLANT);
        eq("refrigerante", 80.0, Elm327.coolant(coolant));
        int[] voltage = Elm327.parsePid("41 42 36 00\r>", Elm327.PID_VOLTAGE);
        eq("voltaje", 13.824, Elm327.voltage(voltage));
        int[] throttle = Elm327.parsePid("41 11 80\r>", Elm327.PID_THROTTLE);
        check("acelerador", Elm327.percent(throttle) > 49
                && Elm327.percent(throttle) < 51);
        List<String> dtc = Elm327.parseDtcs("43 01 33 00 00 00 00\r>");
        eq("un dtc", 1, dtc.size());
        eq("dtc P0133", "P0133", dtc.get(0));
        eq("sin dtc", 0, Elm327.parseDtcs("43 00\r>").size());
        eq("protocolo", "CAN 11 bits / 500 kbps", Elm327.describeProtocol("A6"));
        check("sin datos", Elm327.isNoData("NO DATA\r>"));
        check("respuesta negativa", Elm327.parsePid("7F 01 12\r>", 0x0C) == null);
    }

    private static void testWaze() {
        WazeMeta a = WazeMeta.parse(
                "Gira a la derecha en Calle 26",
                "1.2 km · 4 min",
                "",
                "7:25 p. m. ETA",
                true, "navigation");
        eq("waze instrucción", "Gira a la derecha en Calle 26", a.instruction);
        eq("waze distancia", "1.2 km", a.distance);
        eq("waze duración", "4 min", a.duration);
        eq("waze eta", "7:25 p. m.", a.eta);
        check("waze activo", a.active);

        WazeMeta b = WazeMeta.parse(
                "500 m",
                "Turn right onto Main St",
                "",
                "17 min · 0.8 mi · 7:25 PM ETA",
                true, "navigation");
        eq("waze maniobra", "Turn right onto Main St", b.instruction);
        eq("waze distancia 2", "500 m", b.distance);
        eq("waze duración 2", "17 min", b.duration);
        eq("waze eta 2", "7:25 PM", b.eta);
    }

    private static void eq(String name, Object expected, Object actual) {
        boolean same = expected == null ? actual == null : expected.equals(actual);
        if (same) {
            ok++;
        } else {
            fail++;
            System.out.println("FALLO " + name + ": esperado <" + expected
                    + "> obtenido <" + actual + ">");
        }
    }

    private static void eq(String name, double expected, double actual) {
        if (Math.abs(expected - actual) < 0.0001) {
            ok++;
        } else {
            fail++;
            System.out.println("FALLO " + name + ": esperado <" + expected
                    + "> obtenido <" + actual + ">");
        }
    }

    private static void eq(String name, int expected, int actual) {
        if (expected == actual) ok++;
        else {
            fail++;
            System.out.println("FALLO " + name + ": esperado <" + expected
                    + "> obtenido <" + actual + ">");
        }
    }

    private static void check(String name, boolean condition) {
        if (condition) ok++;
        else {
            fail++;
            System.out.println("FALLO " + name);
        }
    }
}
