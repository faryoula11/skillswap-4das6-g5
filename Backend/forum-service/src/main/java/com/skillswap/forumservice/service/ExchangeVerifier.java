package com.skillswap.forumservice.service;

import feign.FeignException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import com.skillswap.forumservice.client.ExchangeClient;
import com.skillswap.forumservice.dto.ExchangeDto;
import com.skillswap.forumservice.exception.ConflictException;
import com.skillswap.forumservice.exception.ForbiddenException;
import com.skillswap.forumservice.exception.NotFoundException;
import com.skillswap.forumservice.exception.ServiceUnavailableException;

/**
 * R8 : un sujet peut être lié à un échange (question posée après une séance).
 * On appelle exchange-service (synchrone) pour vérifier que :
 *  - l'échange existe (sinon 404) ;
 *  - le membre connecté en fait partie (sinon 403) ;
 *  - l'échange porte sur la même compétence que le sujet (sinon 409).
 * Pas de réponse dans les 2 s : 503, et rien n'est créé.
 * app.exchange-check.enabled=false permet de tester le forum seul.
 */
@Service
public class ExchangeVerifier {

    private static final Logger log = LoggerFactory.getLogger(ExchangeVerifier.class);

    private final ExchangeClient exchangeClient;
    private final boolean enabled;

    public ExchangeVerifier(ExchangeClient exchangeClient,
                            @Value("${app.exchange-check.enabled:true}") boolean enabled) {
        this.exchangeClient = exchangeClient;
        this.enabled = enabled;
    }

    public void verifyParticipant(Long exchangeId, String userId, Long skillId) {
        if (!enabled || exchangeId == null) {
            return;
        }
        ExchangeDto exchange;
        try {
            exchange = exchangeClient.getExchange(exchangeId);
        } catch (FeignException.NotFound e) {
            throw new NotFoundException("L'échange " + exchangeId + " n'existe pas.");
        } catch (FeignException.Forbidden e) {
            throw new ForbiddenException("Vous ne participez pas à l'échange " + exchangeId + ".");
        } catch (FeignException e) {
            log.warn("exchange-service indisponible : {}", e.getMessage());
            throw new ServiceUnavailableException("exchange-service ne répond pas, réessayez plus tard.", e);
        } catch (RuntimeException e) {
            log.warn("Appel à exchange-service impossible : {}", e.getMessage());
            throw new ServiceUnavailableException("exchange-service ne répond pas, réessayez plus tard.", e);
        }
        if (exchange == null) {
            throw new NotFoundException("L'échange " + exchangeId + " n'existe pas.");
        }
        if (!exchange.hasParticipant(userId)) {
            throw new ForbiddenException("Vous ne participez pas à l'échange " + exchangeId + ".");
        }
        if (exchange.skillId() != null && !exchange.skillId().equals(skillId)) {
            throw new ConflictException("L'échange " + exchangeId + " ne porte pas sur la compétence " + skillId + ".");
        }
    }
}
