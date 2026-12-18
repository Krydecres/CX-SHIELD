package com.cxshield.backend.privacy;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
public class PrivacyRetentionJob {
    private static final Logger log=LoggerFactory.getLogger(PrivacyRetentionJob.class);
    private final PrivacyRepository repository;
    public PrivacyRetentionJob(PrivacyRepository repository){this.repository=repository;}

    /** Daily job is opt-in per tenant; individual policies are also disabled by default. */
    @Scheduled(cron="${cxshield.privacy.retention-cron:0 20 2 * * *}",zone="Asia/Ho_Chi_Minh")
    public void runEnabledPolicies(){
        for(var businessId:repository.businessesWithAutomaticRetention()){
            try{repository.executeRetention(businessId);}
            catch(RuntimeException ex){log.error("Privacy retention job failed for business {}",businessId,ex);}
        }
    }
}
