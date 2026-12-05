package com.devpilot.task.repository;

import java.util.List;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import com.devpilot.task.entity.TaskEvent;

public interface TaskEventRepository extends JpaRepository<TaskEvent, UUID> {
    List<TaskEvent> findAllByTaskIdOrderByCreatedAtAsc(UUID taskId);
}
