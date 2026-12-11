package com.quizarena.quizbattle.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.ImportResource;

/**
 * Spring configuration loading XML-defined game settings and coordinating scoring profiles.
 */
@Configuration
@ImportResource("classpath:beans.xml")
public class ScoringConfig {
}
