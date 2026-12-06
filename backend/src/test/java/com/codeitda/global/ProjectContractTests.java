package com.codeitda.global;

import jakarta.persistence.*;
import java.nio.file.*;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class ProjectContractTests {
    @Test void allThirteenEntitiesUseGeneratedNumericPrimaryKeys() throws Exception {
        var entities=java.util.List.of("member.Member","auth.AuthSession","auth.RefreshToken","subject.Subject","subject.SubjectArea",
            "subject.SubjectUnit","concept.Concept","concept.ConceptLearningRecord","github.oauth.GitHubIdentity",
            "github.repository.GitHubRepositorySelection","auth.mail.AccountMailToken","auth.mail.EmailVerification","settings.MemberSettings");
        for(String name:entities) {
            var type=Class.forName("com.codeitda."+name);
            var keys=java.util.Arrays.stream(type.getDeclaredFields()).filter(f->f.isAnnotationPresent(Id.class)).toList();
            assertEquals(1,keys.size(),name);
            var key=keys.getFirst(); assertEquals(Long.class,key.getType(),name);
            assertNotNull(key.getAnnotation(GeneratedValue.class),name);
            assertEquals(GenerationType.IDENTITY,key.getAnnotation(GeneratedValue.class).strategy(),name);
        }
    }
    @Test void domainCodeUsesOtherDomainsServicesRatherThanRepositories() throws Exception {
        Path root=Path.of("src/main/java/com/codeitda");
        try(var paths=Files.walk(root)) {
            for(Path file:paths.filter(p->p.toString().endsWith(".java")).toList()) {
                String domain=root.relativize(file).getName(0).toString();
                String name="com.codeitda."+root.relativize(file).toString().replace('\\','.').replace('/','.').replaceFirst("\\.java$","");
                var type=Class.forName(name,false,getClass().getClassLoader());
                for(var field:type.getDeclaredFields()) {
                    var dependency=field.getType();
                    if(org.springframework.data.repository.Repository.class.isAssignableFrom(dependency)
                            && dependency.getName().startsWith("com.codeitda."))
                        assertEquals(domain,dependency.getName().split("\\.")[2],file+": use the owning domain Service");
                }
            }
        }
    }
}
