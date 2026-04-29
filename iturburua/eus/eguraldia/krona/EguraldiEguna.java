package eus.eguraldia.krona;

import java.util.List;

public record EguraldiEguna(
        String data,
        String astekoEguna,
        String zeruEgoeraKodea,
        String zeruEgoeraTestua,
        String tenperaturaMinimoa,
        String tenperaturaMaximoa,
        String prezipitazioProbabilitatea,
        List<EguraldiTartea> xehetasunak) {
}
