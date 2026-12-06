package com.codeitda.settings;

import com.codeitda.member.MemberService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class SettingsService {
    public record View(String conceptFilter,int statisticsDays) {}
    private final MemberSettingsRepository settings;
    private final MemberService members;
    public SettingsService(MemberSettingsRepository settings,MemberService members) { this.settings=settings; this.members=members; }
    @Transactional(readOnly=true)
    public View get(long id) {
        members.get(id);
        return settings.findByMemberId(id).map(s->new View(s.conceptFilter,s.statisticsDays)).orElse(new View("all",90));
    }
    @Transactional
    public View save(long id,String filter,int days) {
        members.lockForLearning(id);
        // Keep validation at the domain boundary as well as the HTTP boundary.
        if(filter==null || !java.util.Set.of("all","remaining","completed").contains(filter) || !java.util.Set.of(30,90,365).contains(days))
            throw new com.codeitda.global.ApiException(org.springframework.http.HttpStatus.BAD_REQUEST,"INVALID_SETTINGS","학습 설정 값을 확인해주세요.");
        settings.findByMemberId(id).ifPresentOrElse(s->s.update(filter,days),()->settings.save(new MemberSettings(id,filter,days)));
        return new View(filter,days);
    }
}
