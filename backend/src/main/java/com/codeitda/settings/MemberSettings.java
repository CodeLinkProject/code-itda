package com.codeitda.settings;

import jakarta.persistence.*;

@Entity @Table(name="member_settings")
public class MemberSettings {
    @Id @GeneratedValue(strategy=GenerationType.IDENTITY) Long id;
    @Column(name="member_id",nullable=false,unique=true) Long memberId;
    @Column(name="concept_filter",nullable=false,length=12) String conceptFilter;
    @Column(name="statistics_days",nullable=false) int statisticsDays;
    protected MemberSettings() {}
    MemberSettings(long memberId,String conceptFilter,int statisticsDays) {
        this.memberId=memberId; this.conceptFilter=conceptFilter; this.statisticsDays=statisticsDays;
    }
    void update(String filter,int days) { this.conceptFilter=filter; this.statisticsDays=days; }
}
