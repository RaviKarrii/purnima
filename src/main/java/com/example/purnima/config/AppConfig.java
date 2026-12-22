package com.example.purnima.config;

import com.example.purnima.PurnimaAstrology;
import com.example.purnima.util.SwissEphCalculator;
import org.springframework.boot.actuate.info.Info;
import org.springframework.boot.actuate.info.InfoContributor;
import org.springframework.context.MessageSource;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.support.ReloadableResourceBundleMessageSource;
import org.springframework.web.servlet.LocaleResolver;
import org.springframework.web.servlet.i18n.AcceptHeaderLocaleResolver;

import java.util.Locale;

@Configuration
public class AppConfig {

    @Bean
    public PurnimaAstrology purnimaAstrology() {
        // Use accurate calculations (Swiss Ephemeris) by default
        return new PurnimaAstrology(true);
    }

    @Bean
    public MessageSource messageSource() {
        ReloadableResourceBundleMessageSource messageSource = new ReloadableResourceBundleMessageSource();
        messageSource.setBasename("classpath:messages");
        messageSource.setDefaultEncoding("UTF-8");
        messageSource.setCacheSeconds(3600); // Cache for 1 hour
        return messageSource;
    }

    @Bean
    public LocaleResolver localeResolver() {
        AcceptHeaderLocaleResolver localeResolver = new AcceptHeaderLocaleResolver();
        localeResolver.setDefaultLocale(Locale.US);
        return localeResolver;
    }

    /**
     * Surfaces which ephemeris back end is active at {@code /actuator/info}, so a deployment can be
     * checked without reading logs.
     */
    @Bean
    public InfoContributor ephemerisInfoContributor() {
        return new InfoContributor() {
            @Override
            public void contribute(Info.Builder builder) {
                boolean configured = SwissEphCalculator.isEphemerisConfigured();
                builder.withDetail("ephemeris", java.util.Map.of(
                        "mode", configured ? "swiss-ephemeris-files" : "moshier-builtin",
                        "path", configured ? SwissEphCalculator.getEphemerisPath() : ""));
            }
        };
    }
}
