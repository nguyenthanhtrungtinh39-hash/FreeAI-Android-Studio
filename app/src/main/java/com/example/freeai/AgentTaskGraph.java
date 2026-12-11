package com.example.freeai;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Immutable dependency graph for specialist-agent tasks.
 * Execution order is deterministic and topological. Independent tasks may
 * run concurrently when every selected provider explicitly supports it.
 */
public final class AgentTaskGraph {
    public static final class Task {
        private final String id;
        private final AgentRole role;
        private final List<String> dependencies;

        public Task(String id, AgentRole role, List<String> dependencies) {
            if (id == null || id.trim().isEmpty()) {
                throw new IllegalArgumentException("Task id is empty");
            }
            if (role == null) throw new IllegalArgumentException("Task role is required");
            if (dependencies == null) throw new IllegalArgumentException("Task dependencies are required");
            this.id = id.trim();
            this.role = role;
            List<String> copy = new ArrayList<>();
            for (String dependency : dependencies) {
                if (dependency == null || dependency.trim().isEmpty()) {
                    throw new IllegalArgumentException("Task dependency id is empty");
                }
                copy.add(dependency.trim());
            }
            if (copy.size() != new java.util.HashSet<>(copy).size()) {
                throw new IllegalArgumentException("Task contains duplicate dependencies: " + this.id);
            }
            this.dependencies = Collections.unmodifiableList(copy);
        }

        public String getId() { return id; }
        public AgentRole getRole() { return role; }
        public List<String> getDependencies() { return dependencies; }
    }

    private final List<Task> executionOrder;

    public AgentTaskGraph(List<Task> tasks) {
        if (tasks == null || tasks.isEmpty()) {
            throw new IllegalArgumentException("Agent task graph is empty");
        }
        Map<String, Task> byId = new LinkedHashMap<>();
        for (Task task : tasks) {
            if (task == null) throw new IllegalArgumentException("Agent task graph contains a null task");
            if (byId.put(task.getId(), task) != null) {
                throw new IllegalArgumentException("Duplicate task id: " + task.getId());
            }
        }

        Map<String, Integer> indegree = new HashMap<>();
        Map<String, List<String>> dependents = new HashMap<>();
        for (Task task : byId.values()) {
            indegree.put(task.getId(), task.getDependencies().size());
            for (String dependency : task.getDependencies()) {
                if (!byId.containsKey(dependency)) {
                    throw new IllegalArgumentException(
                        "Unknown dependency " + dependency + " for task " + task.getId());
                }
                if (task.getId().equals(dependency)) {
                    throw new IllegalArgumentException("Task cannot depend on itself: " + task.getId());
                }
                dependents.computeIfAbsent(dependency, ignored -> new ArrayList<>()).add(task.getId());
            }
        }

        ArrayDeque<String> ready = new ArrayDeque<>();
        for (Task task : byId.values()) {
            if (indegree.get(task.getId()) == 0) ready.addLast(task.getId());
        }
        List<Task> ordered = new ArrayList<>();
        while (!ready.isEmpty()) {
            String id = ready.removeFirst();
            ordered.add(byId.get(id));
            for (String dependent : dependents.getOrDefault(id, Collections.emptyList())) {
                int remaining = indegree.get(dependent) - 1;
                indegree.put(dependent, remaining);
                if (remaining == 0) ready.addLast(dependent);
            }
        }
        if (ordered.size() != byId.size()) {
            List<String> cyclic = new ArrayList<>();
            for (Task task : byId.values()) {
                if (indegree.get(task.getId()) > 0) cyclic.add(task.getId());
            }
            throw new IllegalArgumentException("Agent task graph contains a cycle: " + cyclic);
        }
        this.executionOrder = Collections.unmodifiableList(ordered);
    }

    public List<Task> getExecutionOrder() { return executionOrder; }

    public static AgentTaskGraph sequential(List<AgentRole> roles) {
        if (roles == null || roles.isEmpty()) {
            throw new IllegalArgumentException("Agent pipeline is empty");
        }
        List<Task> tasks = new ArrayList<>();
        String previousId = null;
        for (int i = 0; i < roles.size(); i++) {
            AgentRole role = roles.get(i);
            if (role == null) throw new IllegalArgumentException("Agent pipeline contains a null role");
            String id = "step-" + (i + 1);
            List<String> dependencies = previousId == null
                ? Collections.emptyList() : Collections.singletonList(previousId);
            tasks.add(new Task(id, role, dependencies));
            previousId = id;
        }
        return new AgentTaskGraph(tasks);
    }
}
