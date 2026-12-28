package com.basewebapp.consumercheck;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/** Applicazione minima che consuma lo starter AI/ML come farebbe un'applicazione reale. */
@SpringBootApplication
public class ConsumerCheckApplication {

    /**
     * Avvia l'applicazione.
     *
     * @param args argomenti della riga di comando, passati a Spring Boot
     */
    public static void main(String[] args) {
        SpringApplication.run(ConsumerCheckApplication.class, args);
    }
}
