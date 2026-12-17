package by.danefka.tgg_bot_for_oop.service;

import by.danefka.tgg_bot_for_oop.model.*;
import by.danefka.tgg_bot_for_oop.repository.*;
import by.danefka.tgg_bot_for_oop.validation.*;

import lombok.RequiredArgsConstructor;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.*;

@Service
@RequiredArgsConstructor
@Transactional
public class TrainingService {
    private final StudentRepository students;
    private final TaskRepository tasks;
    private final TrainingSessionRepository sessions;
    private final AttemptRepository attempts;
    private final TaskFileRepository files;

    private Student lock(long user) {
        students.register(user);
        return students.lock(user);
    }

    @Transactional(readOnly = true)
    public Optional<TrainingSession> active(long user) {
        return sessions.findByStudentIdAndState(user, TrainingSession.State.OPEN);
    }

    public TrainingSession next(long user, String slot) {
        Student student = lock(user);
        var current = active(user);
        if (current.isPresent() && current.get().getTask().getSlot().equals(slot))
            return current.get();
        Task next =
                tasks.findNext(user, slot)
                        .orElseThrow(
                                () ->
                                        new IllegalArgumentException(
                                                "Для этого номера пока нет заданий."));
        return open(student, next, current);
    }

    public TrainingSession repeat(long user, long taskId) {
        Student student = lock(user);
        Task task =
                mistakes(user).stream()
                        .filter(t -> t.getId() == taskId)
                        .findFirst()
                        .orElseThrow(
                                () ->
                                        new IllegalArgumentException(
                                                "Это задание уже убрано из списка ошибок."));
        var current = active(user);
        if (current.isPresent() && current.get().getTask().getId().equals(taskId))
            return current.get();
        return open(student, task, current);
    }

    private TrainingSession open(Student student, Task task, Optional<TrainingSession> current) {
        current.ifPresent(TrainingSession::abandon);
        sessions.flush();
        return sessions.save(new TrainingSession(student, task));
    }

    public TrainingSession hintOrSolution(long user, long sessionId, boolean solution) {
        lock(user);
        var session = requireActive(user, sessionId);
        if (solution) session.reveal();
        else session.useHint();
        return session;
    }

    public TrainingSession requireActive(long user, long id) {
        return active(user)
                .filter(s -> s.getId() == id)
                .orElseThrow(
                        () ->
                                new IllegalArgumentException(
                                        "Эта карточка уже закрыта. Открой текущую через"
                                            + " /practice."));
    }

    @Transactional(readOnly = true)
    public Optional<Attempt> previous(long updateId) {
        return attempts.findByUpdateId(updateId);
    }

    public Attempt finish(
            long user,
            long sessionId,
            long updateId,
            String answer,
            String file,
            CheckResult result) {
        lock(user);
        var previous = attempts.findByUpdateId(updateId);
        if (previous.isPresent()) return previous.get();
        var session = requireActive(user, sessionId);
        session.record(result.correct());
        return attempts.save(
                new Attempt(session, updateId, answer, file, result.correct(), result.feedback()));
    }

    @Transactional(readOnly = true)
    public List<String> materials(long taskId) {
        return files.findByTaskIdOrderById(taskId).stream().map(TaskFile::getFilename).toList();
    }

    @Transactional(readOnly = true)
    public List<Task> mistakes(long user) {
        var outstanding = new LinkedHashMap<Long, Task>();
        for (var s : sessions.findByStudentIdOrderById(user)) {
            Task t = s.getTask();
            if (s.getState() == TrainingSession.State.INDEPENDENT) outstanding.remove(t.getId());
            else if (s.getSubmissions() > 0 || s.getState() == TrainingSession.State.SHOWN)
                outstanding.put(t.getId(), t);
        }
        return List.copyOf(outstanding.values());
    }

    public record TopicProgress(String topic, long independent, long assisted, long total) {}

    @Transactional(readOnly = true)
    public List<TopicProgress> progress(long user) {
        var topics = new LinkedHashMap<String, Set<Long>>();
        var independent = new HashSet<Long>();
        var assisted = new HashSet<Long>();
        for (var s : sessions.findByStudentIdOrderById(user)) {
            Task t = s.getTask();
            topics.computeIfAbsent(t.getTopic(), ignored -> new HashSet<>()).add(t.getId());
            if (s.getState() == TrainingSession.State.INDEPENDENT) independent.add(t.getId());
            if (s.getState() == TrainingSession.State.ASSISTED) assisted.add(t.getId());
        }
        assisted.removeAll(independent);
        return topics.entrySet().stream()
                .map(
                        e ->
                                new TopicProgress(
                                        e.getKey(),
                                        e.getValue().stream().filter(independent::contains).count(),
                                        e.getValue().stream().filter(assisted::contains).count(),
                                        e.getValue().size()))
                .toList();
    }
}
