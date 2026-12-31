package com.cxshield.backend.privacy;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.stereotype.Repository;

import com.cxshield.backend.db.Db;
import com.cxshield.backend.privacy.PrivacyDtos.Policy;
import com.cxshield.backend.privacy.PrivacyDtos.Settings;
import com.cxshield.backend.privacy.PrivacyDtos.SubjectRequest;
import com.cxshield.backend.privacy.PrivacyDtos.UpsertPolicy;
import com.cxshield.backend.privacy.PrivacyDtos.CustomerOption;

@Repository
public class PrivacyRepository {
    private final Db db;
    public PrivacyRepository(Db db) { this.db = db; }

    public Settings settings(UUID businessId) {
        return db.one(db.service(), Settings.class, "select auto_retention_enabled, show_consent, require_consent, policy_url from security_privacy_settings where business_id=?", businessId)
                .orElse(new Settings(false, true, false, null));
    }
    public void saveSettings(UUID businessId, Settings s) {
        db.update(db.service(), "insert into security_privacy_settings (business_id,auto_retention_enabled,show_consent,require_consent,policy_url) values (?,?,?,?,?) on conflict (business_id) do update set auto_retention_enabled=excluded.auto_retention_enabled,show_consent=excluded.show_consent,require_consent=excluded.require_consent,policy_url=excluded.policy_url,updated_at=now()",
                businessId, s.autoRetentionEnabled(), s.showConsent(), s.requireConsent(), s.policyUrl());
    }
    public List<Policy> policies(UUID businessId) {
        return db.list(db.service(), Policy.class, "select id,data_type,action::text,after_days,enabled,updated_at from retention_policies where business_id=? order by data_type", businessId);
    }
    public Policy savePolicy(UUID businessId, UpsertPolicy p) {
        return db.one(db.service(), Policy.class, "insert into retention_policies(business_id,data_type,action,after_days,enabled) values(?,?,?,?,?) on conflict(business_id,data_type) do update set action=excluded.action,after_days=excluded.after_days,enabled=excluded.enabled,updated_at=now() returning id,data_type,action::text,after_days,enabled,updated_at",
                businessId,p.dataType(),p.action(),p.afterDays(),p.enabled()).orElseThrow();
    }
    public List<SubjectRequest> requests(UUID businessId) {
        return db.list(db.service(), SubjectRequest.class, "select id,code,customer_id,type::text,channel,received_at,due_at,status::text,result_file_url from data_subject_requests where business_id=? order by received_at desc", businessId);
    }
    public boolean ownsCustomer(UUID businessId, UUID customerId) {
        // The JDBC scalar endpoint returns PostgreSQL booleans as "t"/"f", which are not JSON booleans.
        return Integer.valueOf(1).equals(db.value(db.service(), Integer.class,
                "select case when exists(select 1 from customers where business_id=? and id=?) then 1 else 0 end",
                businessId, customerId));
    }
    public List<CustomerOption> customers(UUID businessId) {
        return db.list(db.service(),CustomerOption.class,"select id,coalesce(full_name,name,'Khách hàng') as name,coalesce(phone_number,phone) as phone from customers where business_id=? and anonymized_at is null order by coalesce(full_name,name,'') limit 500",businessId);
    }
    public SubjectRequest createRequest(UUID businessId, UUID customerId, String type, String channel) {
        String code = "DSR-" + UUID.randomUUID().toString().substring(0,8).toUpperCase();
        return db.one(db.service(), SubjectRequest.class, "insert into data_subject_requests(business_id,code,customer_id,type,channel) values(?,?,?,?,?) returning id,code,customer_id,type::text,channel,received_at,due_at,status::text,result_file_url",
                businessId,code,customerId,type,channel).orElseThrow();
    }
    public Optional<SubjectRequest> updateRequest(UUID businessId, UUID id, String status, String fileUrl) {
        return db.one(db.service(), SubjectRequest.class, "select id,code,customer_id,type::text,channel,received_at,due_at,status::text,result_file_url from public.update_data_subject_request(?,?,?::dsr_status,?)", businessId,id,status,fileUrl);
    }
    public int countEligibleCustomers(UUID businessId, int days) {
        return db.value(db.service(), Integer.class, "select count(*)::int from customers where business_id=? and created_at < now() - (? * interval '1 day')",businessId,days);
    }
    public int countEligible(UUID businessId, String type, int days) {
        return switch(type) {
            case "CUSTOMER_PROFILE" -> countEligibleCustomers(businessId,days);
            case "FEEDBACK" -> db.value(db.service(),Integer.class,"select count(*)::int from feedbacks where business_id=? and created_at < now() - (? * interval '1 day')",businessId,days);
            case "SURVEY_SESSION" -> db.value(db.service(),Integer.class,"select count(*)::int from survey_sessions where business_id=? and started_at < now() - (? * interval '1 day')",businessId,days);
            case "SURVEY_RESPONSE" -> db.value(db.service(),Integer.class,"select count(*)::int from survey_responses where business_id=? and rated_at < now() - (? * interval '1 day')",businessId,days);
            case "SURVEY_ANSWER" -> db.value(db.service(),Integer.class,"select count(*)::int from survey_answers where business_id=? and submitted_at < now() - (? * interval '1 day')",businessId,days);
            case "NPS_RESPONSE" -> db.value(db.service(),Integer.class,"select count(*)::int from nps_responses where business_id=? and submitted_at < now() - (? * interval '1 day')",businessId,days);
            case "POS_TRANSACTION" -> db.value(db.service(),Integer.class,"select count(*)::int from pos_transactions pt join pos_integrations pi on pi.id=pt.integration_id join branches b on b.id=pi.branch_id where b.business_id=? and pt.paid_at < now() - (? * interval '1 day')",businessId,days);
            default -> 0;
        };
    }
    public List<UUID> businessesWithAutomaticRetention() {
        return db.list(db.service(),UUID.class,"select business_id from security_privacy_settings where auto_retention_enabled=true");
    }
    public void executeRetention(UUID businessId) {
        db.one(db.service(),PrivacyDtos.RunCounts.class,"select anonymized_count,deleted_count from public.execute_privacy_retention(?)",businessId);
    }
}
