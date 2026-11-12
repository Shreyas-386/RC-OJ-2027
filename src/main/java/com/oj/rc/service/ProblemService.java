package com.oj.rc.service;

import com.oj.rc.dto.ProblemAccuracyResponse;
import com.oj.rc.dto.ProblemDetailResponse;
import com.oj.rc.dto.ProblemRequest;
import com.oj.rc.dto.SampleRequest;
import com.oj.rc.dto.SampleResponse;
import com.oj.rc.entity.Problem;
import com.oj.rc.entity.ProblemSample;
import com.oj.rc.exception.ApiException;
import com.oj.rc.repository.EventRepository;
import com.oj.rc.repository.ProblemRepository;
import com.oj.rc.repository.ProblemSampleRepository;
import com.oj.rc.repository.SubmissionRepository;
import com.oj.rc.security.JwtUser;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

/** Business logic behind the /problems endpoints (poblemcontroller.js in the Node app). */
@Service
public class ProblemService {

    private static final String ACCEPTED = "accepted";

    private final ProblemRepository problemRepository;
    private final ProblemSampleRepository sampleRepository;
    private final SubmissionRepository submissionRepository;
    private final EventRepository eventRepository;

    public ProblemService(ProblemRepository problemRepository,
                          ProblemSampleRepository sampleRepository,
                          SubmissionRepository submissionRepository,
                          EventRepository eventRepository) {
        this.problemRepository = problemRepository;
        this.sampleRepository = sampleRepository;
        this.submissionRepository = submissionRepository;
        this.eventRepository = eventRepository;
    }

    // ---------- reading ----------

    /** The problems of the event and group (junior or senior) that are written in the user's token. */
    public List<ProblemDetailResponse> getProblemsForUser(JwtUser user) {
        if (user.eventId() == null || user.junior() == null) {
            // Node failed here too: only user tokens contain event_id and isjunior
            throw new ApiException(HttpStatus.INTERNAL_SERVER_ERROR, "Failed to fetch problems");
        }

        List<Problem> problems = problemRepository.findByEventIdAndJuniorOrderByIdAsc(user.eventId(), user.junior());
        Map<Integer, List<ProblemSample>> samplesByProblem = loadSamples(problems);
        return problems.stream()
                .map(problem -> ProblemDetailResponse.from(problem, samplesByProblem.getOrDefault(problem.getId(), List.of())))
                .toList();
    }

    public ProblemDetailResponse getProblem(Integer id) {
        Problem problem = findProblem(id);
        return ProblemDetailResponse.from(problem, sampleRepository.findByProblemIdOrderByIdAsc(id));
    }

    /** For each problem of the user's event and group: how many submissions were accepted. */
    public List<ProblemAccuracyResponse> getAccuracy(JwtUser user) {
        if (user.eventId() == null || user.junior() == null) {
            throw new ApiException(HttpStatus.INTERNAL_SERVER_ERROR, "Internal server error");
        }

        return problemRepository.findByEventIdAndJuniorOrderByIdAsc(user.eventId(), user.junior()).stream()
                .map(problem -> accuracyOf(problem, user.eventId()))
                .toList();
    }

    // ---------- admin: problems ----------

    @Transactional
    public ProblemDetailResponse createProblem(ProblemRequest request) {
        if (!StringUtils.hasText(request.title())
                || !StringUtils.hasText(request.description())
                || request.eventId() == null) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Missing required fields");
        }
        requireEventExists(request.eventId());
        requireValidSamples(request.samples());

        // Fields that are not sent keep the defaults of the Problem entity (score 50, junior false, ...)
        Problem problem = new Problem();
        problem.setTitle(request.title());
        problem.setDescription(request.description());
        problem.setInputFormat(request.inputFormat());
        problem.setOutputFormat(request.outputFormat());
        problem.setConstraints(request.constraints());
        problem.setEventId(request.eventId());
        if (request.score() != null) {
            problem.setScore(request.score());
        }
        if (request.junior() != null) {
            problem.setJunior(request.junior());
        }
        if (request.timeLimit() != null) {
            problem.setTimeLimit(request.timeLimit());
        }
        if (request.memoryLimit() != null) {
            problem.setMemoryLimit(request.memoryLimit());
        }

        Problem saved = problemRepository.save(problem);
        saveSamples(saved.getId(), request.samples());
        return ProblemDetailResponse.from(saved);
    }

    /**
     * Partial update. As in Node, a field that is missing, empty or 0 keeps its old value.
     * If "samples" is sent, all old samples are replaced by the new ones.
     */
    @Transactional
    public ProblemDetailResponse updateProblem(Integer id, ProblemRequest request) {
        Problem problem = problemRepository.findById(id)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Problem with ID " + id + " not found"));
        if (request.eventId() != null && request.eventId() != 0) {
            requireEventExists(request.eventId());
        }
        requireValidSamples(request.samples());

        problem.setTitle(textOrOld(request.title(), problem.getTitle()));
        problem.setDescription(textOrOld(request.description(), problem.getDescription()));
        problem.setScore(numberOrOld(request.score(), problem.getScore()));
        problem.setInputFormat(textOrOld(request.inputFormat(), problem.getInputFormat()));
        problem.setOutputFormat(textOrOld(request.outputFormat(), problem.getOutputFormat()));
        problem.setConstraints(textOrOld(request.constraints(), problem.getConstraints()));
        problem.setTimeLimit(numberOrOld(request.timeLimit(), problem.getTimeLimit()));
        problem.setMemoryLimit(numberOrOld(request.memoryLimit(), problem.getMemoryLimit()));
        problem.setEventId(numberOrOld(request.eventId(), problem.getEventId()));
        if (request.junior() != null) {
            problem.setJunior(request.junior());
        }
        problemRepository.save(problem);

        if (request.samples() != null) {
            sampleRepository.deleteByProblemId(id);
            saveSamples(id, request.samples());
        }
        return ProblemDetailResponse.from(problem);
    }

    /**
     * Same rule as the database in the Node setup (foreign keys with ON DELETE RESTRICT):
     * a problem that still has samples or submissions cannot be deleted.
     */
    @Transactional
    public void deleteProblem(Integer id) {
        Problem problem = findProblem(id);
        if (sampleRepository.existsByProblemId(id) || submissionRepository.existsByProblemId(id)) {
            throw new ApiException(HttpStatus.CONFLICT,
                    "Problem cannot be deleted because it still has samples or submissions");
        }
        problemRepository.delete(problem);
    }

    // ---------- admin: samples ----------

    public SampleResponse addSample(Integer problemId, SampleRequest request) {
        findProblem(problemId);
        requireValidSample(request);

        ProblemSample sample = toSample(problemId, request);
        return SampleResponse.from(sampleRepository.save(sample));
    }

    /** Partial update of one sample (missing or empty text keeps the old value). */
    public SampleResponse updateSample(Integer sampleId, SampleRequest request) {
        ProblemSample sample = sampleRepository.findById(sampleId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Sample with ID " + sampleId + " not found"));

        sample.setInput(textOrOld(request.input(), sample.getInput()));
        sample.setOutput(textOrOld(request.output(), sample.getOutput()));
        if (request.explanation() != null) {
            sample.setExplanation(request.explanation());
        }
        return SampleResponse.from(sampleRepository.save(sample));
    }

    // ---------- helpers ----------

    private Problem findProblem(Integer id) {
        return problemRepository.findById(id)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Problem not found"));
    }

    private void requireEventExists(Integer eventId) {
        if (!eventRepository.existsById(eventId)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Event not found");
        }
    }

    // The input and output columns are NOT NULL (an empty text is allowed, for problems without input)
    private void requireValidSample(SampleRequest sample) {
        if (sample == null || sample.input() == null || sample.output() == null) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Each sample needs an input and an output");
        }
    }

    private void requireValidSamples(List<SampleRequest> samples) {
        if (samples != null) {
            samples.forEach(this::requireValidSample);
        }
    }

    private void saveSamples(Integer problemId, List<SampleRequest> samples) {
        if (samples == null) {
            return;
        }
        sampleRepository.saveAll(samples.stream().map(sample -> toSample(problemId, sample)).toList());
    }

    private ProblemSample toSample(Integer problemId, SampleRequest request) {
        ProblemSample sample = new ProblemSample();
        sample.setProblemId(problemId);
        sample.setInput(request.input());
        sample.setOutput(request.output());
        // Node saved an empty explanation as null
        sample.setExplanation(StringUtils.hasText(request.explanation()) ? request.explanation() : null);
        return sample;
    }

    private Map<Integer, List<ProblemSample>> loadSamples(List<Problem> problems) {
        if (problems.isEmpty()) {
            return Map.of();
        }
        List<Integer> problemIds = problems.stream().map(Problem::getId).toList();
        return sampleRepository.findByProblemIdInOrderByIdAsc(problemIds).stream()
                .collect(Collectors.groupingBy(ProblemSample::getProblemId));
    }

    private ProblemAccuracyResponse accuracyOf(Problem problem, Integer eventId) {
        long total = submissionRepository.countByProblemIdAndEventId(problem.getId(), eventId);
        long accepted = submissionRepository.countByProblemIdAndEventIdAndResult(problem.getId(), eventId, ACCEPTED);
        return new ProblemAccuracyResponse(
                problem.getId(), String.valueOf(total), String.valueOf(accepted), percentText(accepted, total));
    }

    // Always two decimals, like the SQL ROUND(..., 2) in Node: "33.33%", "100.00%", "0.00%"
    private String percentText(long accepted, long total) {
        if (total == 0) {
            return "0.00%";
        }
        BigDecimal percent = BigDecimal.valueOf(accepted * 100)
                .divide(BigDecimal.valueOf(total), 2, RoundingMode.HALF_UP);
        return percent.toPlainString() + "%";
    }

    private String textOrOld(String newValue, String oldValue) {
        return StringUtils.hasText(newValue) ? newValue : oldValue;
    }

    private Integer numberOrOld(Integer newValue, Integer oldValue) {
        return (newValue != null && newValue != 0) ? newValue : oldValue;
    }
}
