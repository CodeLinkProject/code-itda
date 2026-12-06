package com.codeitda.subject;

import com.codeitda.global.ApiException;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service @Transactional(readOnly = true)
public class SubjectService {
    public record View(Long subjectId, String subjectCode, String name) {}
    private final SubjectRepository subjects;
    public SubjectService(SubjectRepository subjects) { this.subjects = subjects; }
    public List<View> list() { return subjects.findAllByOrderByDisplayOrderAscIdAsc().stream().map(this::view).toList(); }
    public View get(long id) {
        return view(subjects.findById(id).orElseThrow(() ->
            new ApiException(HttpStatus.NOT_FOUND, "SUBJECT_NOT_FOUND", "과목을 찾을 수 없습니다.")));
    }
    private View view(Subject s) { return new View(s.getId(), s.getCode(), s.getName()); }
}
