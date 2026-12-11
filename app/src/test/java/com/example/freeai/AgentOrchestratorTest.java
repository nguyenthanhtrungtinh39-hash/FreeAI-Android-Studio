package com.example.freeai;

import org.junit.Test;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.EnumMap;
import java.util.Map;
import java.util.List;
import static org.junit.Assert.*;

/** Regression tests for dependency-aware, model-independent orchestration. */
public class AgentOrchestratorTest {
    private static class FakeProvider implements ModelProvider {
        final List<String> prompts = new ArrayList<>();
        final List<String> userInputs = new ArrayList<>();
        boolean failOnSecond;
        @Override public String getId() { return "fake-test"; }
        @Override public String getDisplayName() { return "Fake test provider"; }
        @Override public boolean isReady() { return true; }
        @Override public String generate(String systemPrompt, List<ChatTurn> turns,
                                         CancellationToken cancellation) throws Exception {
            prompts.add(systemPrompt);
            userInputs.add(turns.get(0).getContent());
            if (failOnSecond && prompts.size() == 2) throw new IllegalStateException("simulated failure");
            assertEquals(1, turns.size());
            assertEquals(ChatTurn.Role.USER, turns.get(0).getRole());
            assertTrue(turns.get(0).getContent().contains("YÊU CẦU GỐC"));
            return "result-" + prompts.size();
        }
    }

    @Test public void runsRolesSequentiallyAndPreservesOutputs() throws Exception {
        FakeProvider provider = new FakeProvider();
        AgentOrchestrator.RunResult result = new AgentOrchestrator(provider).run(
            "Build a sample Android screen",
            Arrays.asList(AgentRole.PLANNER, AgentRole.REVIEWER), null, null);
        assertEquals(2, result.getOutputs().size());
        assertEquals("result-1", result.getOutputs().get(0).getContent());
        assertEquals("result-2", result.getOutputs().get(1).getContent());
        assertEquals("step-1", result.getOutputs().get(0).getTaskId());
        assertTrue(provider.prompts.get(0).contains("PROJECT MANAGER"));
        assertTrue(provider.prompts.get(1).contains("INDEPENDENT CODE REVIEWER"));
        assertTrue(provider.userInputs.get(1).contains("result-1"));
        assertNotNull(result.getRunId());
    }

    @Test public void executesGraphInTopologicalOrder() throws Exception {
        FakeProvider provider = new FakeProvider();
        AgentTaskGraph graph = new AgentTaskGraph(Arrays.asList(
            new AgentTaskGraph.Task("review", AgentRole.REVIEWER, Collections.singletonList("design")),
            new AgentTaskGraph.Task("design", AgentRole.UI_DESIGNER, Collections.singletonList("plan")),
            new AgentTaskGraph.Task("plan", AgentRole.PLANNER, Collections.<String>emptyList())
        ));
        AgentOrchestrator.RunResult result = new AgentOrchestrator(provider).run(
            "Build app", graph, null, null);
        assertEquals(Arrays.asList("plan", "design", "review"), Arrays.asList(
            result.getOutputs().get(0).getTaskId(),
            result.getOutputs().get(1).getTaskId(),
            result.getOutputs().get(2).getTaskId()));
    }

    @Test public void passesOnlyDeclaredDependencyOutputs() throws Exception {
        FakeProvider provider = new FakeProvider();
        AgentTaskGraph graph = new AgentTaskGraph(Arrays.asList(
            new AgentTaskGraph.Task("first", AgentRole.PLANNER, Collections.<String>emptyList()),
            new AgentTaskGraph.Task("independent", AgentRole.UI_DESIGNER, Collections.<String>emptyList()),
            new AgentTaskGraph.Task("review", AgentRole.REVIEWER, Collections.singletonList("first"))
        ));
        new AgentOrchestrator(provider).run("Build app", graph, null, null);
        String reviewInput = provider.userInputs.get(2);
        assertTrue(reviewInput.contains("result-1"));
        assertFalse(reviewInput.contains("result-2"));
    }

    private static class ParallelProvider implements ModelProvider {
        final java.util.concurrent.CountDownLatch branchesStarted =
            new java.util.concurrent.CountDownLatch(2);
        final java.util.concurrent.atomic.AtomicInteger active =
            new java.util.concurrent.atomic.AtomicInteger();
        final java.util.concurrent.atomic.AtomicInteger maxActive =
            new java.util.concurrent.atomic.AtomicInteger();

        @Override public String getId() { return "parallel-test"; }
        @Override public String getDisplayName() { return "Parallel test provider"; }
        @Override public boolean isReady() { return true; }
        @Override public boolean supportsParallelRequests() { return true; }

        @Override public String generate(String systemPrompt, List<ChatTurn> turns,
                                         CancellationToken cancellation) throws Exception {
            int current = active.incrementAndGet();
            maxActive.accumulateAndGet(current, Math::max);
            try {
                String input = turns.get(0).getContent();
                if (systemPrompt.contains("PROJECT MANAGER")) return "plan-output";
                if (systemPrompt.contains("ANDROID UI/UX DESIGNER")) {
                    branchesStarted.countDown();
                    if (!branchesStarted.await(5, java.util.concurrent.TimeUnit.SECONDS)) {
                        throw new IllegalStateException("UI branch did not overlap Android branch");
                    }
                    return "ui-output";
                }
                if (systemPrompt.contains("SENIOR ANDROID ENGINEER")) {
                    branchesStarted.countDown();
                    if (!branchesStarted.await(2, java.util.concurrent.TimeUnit.SECONDS)) {
                        throw new IllegalStateException("Android branch did not overlap UI branch");
                    }
                    return "android-output";
                }
                if (systemPrompt.contains("INDEPENDENT CODE REVIEWER")) {
                    if (!input.contains("ui-output") || !input.contains("android-output")) {
                        throw new IllegalStateException("review started before both dependencies completed");
                    }
                    return "review-output";
                }
                return "other-output";
            } finally {
                active.decrementAndGet();
            }
        }
    }

    @Test public void runsIndependentRemoteBranchesInParallelAndWaitsForBothDependencies()
            throws Exception {
        ParallelProvider provider = new ParallelProvider();
        AgentTaskGraph graph = new AgentTaskGraph(Arrays.asList(
            new AgentTaskGraph.Task("plan", AgentRole.PLANNER, Collections.<String>emptyList()),
            new AgentTaskGraph.Task("ui", AgentRole.UI_DESIGNER, Collections.singletonList("plan")),
            new AgentTaskGraph.Task("android", AgentRole.ANDROID_DEVELOPER, Collections.singletonList("plan")),
            new AgentTaskGraph.Task("review", AgentRole.REVIEWER, Arrays.asList("ui", "android"))
        ));

        AgentOrchestrator.RunResult result = new AgentOrchestrator(provider)
            .run("Build an app", graph, null, null);

        assertTrue("Independent branches should overlap", provider.maxActive.get() >= 2);
        assertEquals(Arrays.asList("plan", "ui", "android", "review"), Arrays.asList(
            result.getOutputs().get(0).getTaskId(),
            result.getOutputs().get(1).getTaskId(),
            result.getOutputs().get(2).getTaskId(),
            result.getOutputs().get(3).getTaskId()
        ));
        assertEquals("review-output", result.getOutputs().get(3).getContent());
    }

    private static class CancellableParallelProvider implements ModelProvider {
        final java.util.concurrent.CountDownLatch started = new java.util.concurrent.CountDownLatch(2);
        @Override public String getId() { return "cancellable-parallel"; }
        @Override public String getDisplayName() { return "Cancellable parallel provider"; }
        @Override public boolean isReady() { return true; }
        @Override public boolean supportsParallelRequests() { return true; }
        @Override public String generate(String systemPrompt, List<ChatTurn> turns,
                                         CancellationToken cancellation) throws Exception {
            started.countDown();
            long deadline = System.nanoTime()
                + java.util.concurrent.TimeUnit.SECONDS.toNanos(5);
            while (!cancellation.isCancellationRequested() && System.nanoTime() < deadline) {
                Thread.sleep(10);
            }
            if (!cancellation.isCancellationRequested()) {
                throw new IllegalStateException("cancellation token was not propagated");
            }
            throw new InterruptedException("cancelled");
        }
    }

    @Test public void cancellationStopsParallelAgentBranches() throws Exception {
        CancellableParallelProvider provider = new CancellableParallelProvider();
        java.util.concurrent.atomic.AtomicBoolean cancelled =
            new java.util.concurrent.atomic.AtomicBoolean(false);
        java.util.concurrent.atomic.AtomicReference<Throwable> failure =
            new java.util.concurrent.atomic.AtomicReference<>();
        AgentTaskGraph graph = new AgentTaskGraph(Arrays.asList(
            new AgentTaskGraph.Task("one", AgentRole.PLANNER, Collections.<String>emptyList()),
            new AgentTaskGraph.Task("two", AgentRole.UI_DESIGNER, Collections.<String>emptyList())
        ));
        Thread runner = new Thread(() -> {
            try {
                new AgentOrchestrator(provider).run(
                    "Cancellation test", graph, () -> cancelled.get(), null
                );
            } catch (Throwable error) {
                failure.set(error);
            }
        });
        runner.setDaemon(true);
        runner.start();
        assertTrue(provider.started.await(5, java.util.concurrent.TimeUnit.SECONDS));
        cancelled.set(true);
        runner.join(7000);
        assertTrue("Agent run should stop after cancellation", !runner.isAlive());
        assertTrue(failure.get() instanceof InterruptedException);
    }

    private static class SequentialOnlyProvider implements ModelProvider {
        final java.util.concurrent.atomic.AtomicInteger active =
            new java.util.concurrent.atomic.AtomicInteger();
        final java.util.concurrent.atomic.AtomicInteger maxActive =
            new java.util.concurrent.atomic.AtomicInteger();
        @Override public String getId() { return "sequential-only"; }
        @Override public String getDisplayName() { return "Sequential-only provider"; }
        @Override public boolean isReady() { return true; }
        @Override public String generate(String systemPrompt, List<ChatTurn> turns,
                                         CancellationToken cancellation) throws Exception {
            int current = active.incrementAndGet();
            maxActive.accumulateAndGet(current, Math::max);
            try {
                Thread.sleep(60);
                return "ok";
            } finally {
                active.decrementAndGet();
            }
        }
    }

    @Test public void keepsProvidersSequentialUnlessTheyOptIn() throws Exception {
        SequentialOnlyProvider provider = new SequentialOnlyProvider();
        AgentTaskGraph graph = new AgentTaskGraph(Arrays.asList(
            new AgentTaskGraph.Task("one", AgentRole.PLANNER, Collections.<String>emptyList()),
            new AgentTaskGraph.Task("two", AgentRole.UI_DESIGNER, Collections.<String>emptyList())
        ));
        new AgentOrchestrator(provider).run("Sequential safety", graph, null, null);
        assertEquals(1, provider.maxActive.get());
    }

    @Test public void routesSpecialistRolesToSeparateProviders() throws Exception {
        FakeProvider plannerProvider = new FakeProvider();
        FakeProvider reviewerProvider = new FakeProvider();
        Map<AgentRole, ModelProvider> overrides = new EnumMap<>(AgentRole.class);
        overrides.put(AgentRole.REVIEWER, reviewerProvider);
        AgentProviderRouter router = new AgentProviderRouter(plannerProvider, overrides);
        AgentTaskGraph graph = new AgentTaskGraph(Arrays.asList(
            new AgentTaskGraph.Task("plan", AgentRole.PLANNER, Collections.<String>emptyList()),
            new AgentTaskGraph.Task("review", AgentRole.REVIEWER, Collections.singletonList("plan"))
        ));

        AgentOrchestrator.RunResult result = AgentOrchestrator.usingRouter(router)
            .run("Build a feature", graph, null, null);

        assertEquals(2, result.getOutputs().size());
        assertEquals(1, plannerProvider.prompts.size());
        assertEquals(1, reviewerProvider.prompts.size());
        assertTrue(plannerProvider.prompts.get(0).contains("PROJECT MANAGER"));
        assertTrue(reviewerProvider.prompts.get(0).contains("INDEPENDENT CODE REVIEWER"));
        assertTrue(reviewerProvider.userInputs.get(0).contains("result-1"));
    }

    @Test public void rejectsUnavailableRoleSpecificProvider() throws Exception {
        FakeProvider fallback = new FakeProvider();
        ModelProvider unavailableReviewer = new FakeProvider() {
            @Override public boolean isReady() { return false; }
        };
        Map<AgentRole, ModelProvider> overrides = new EnumMap<>(AgentRole.class);
        overrides.put(AgentRole.REVIEWER, unavailableReviewer);
        AgentTaskGraph graph = new AgentTaskGraph(Collections.singletonList(
            new AgentTaskGraph.Task("review", AgentRole.REVIEWER, Collections.<String>emptyList())
        ));
        try {
            AgentOrchestrator.usingRouter(new AgentProviderRouter(fallback, overrides))
                .run("Review this", graph, null, null);
            fail("Expected unavailable role provider rejection");
        } catch (IllegalStateException expected) {
            assertTrue(expected.getMessage().contains("Reviewer"));
            assertTrue(fallback.prompts.isEmpty());
        }
    }

    @Test public void rejectsUnknownDependenciesAndCycles() {
        try {
            new AgentTaskGraph(Arrays.asList(
                new AgentTaskGraph.Task("a", AgentRole.PLANNER, Collections.singletonList("missing"))));
            fail("Expected unknown dependency rejection");
        } catch (IllegalArgumentException expected) {
            assertTrue(expected.getMessage().contains("Unknown dependency"));
        }
        try {
            new AgentTaskGraph(Arrays.asList(
                new AgentTaskGraph.Task("a", AgentRole.PLANNER, Collections.singletonList("b")),
                new AgentTaskGraph.Task("b", AgentRole.REVIEWER, Collections.singletonList("a"))));
            fail("Expected cycle rejection");
        } catch (IllegalArgumentException expected) {
            assertTrue(expected.getMessage().contains("cycle"));
        }
    }

    @Test public void rejectsDuplicateTaskIds() {
        try {
            new AgentTaskGraph(Arrays.asList(
                new AgentTaskGraph.Task("same", AgentRole.PLANNER, Collections.<String>emptyList()),
                new AgentTaskGraph.Task("same", AgentRole.REVIEWER, Collections.<String>emptyList())));
            fail("Expected duplicate task rejection");
        } catch (IllegalArgumentException expected) {
            assertTrue(expected.getMessage().contains("Duplicate task id"));
        }
    }

    @Test public void stopsPipelineWhenProviderFails() throws Exception {
        FakeProvider provider = new FakeProvider();
        provider.failOnSecond = true;
        try {
            new AgentOrchestrator(provider).run(
                "Test failure handling",
                Arrays.asList(AgentRole.PLANNER, AgentRole.REVIEWER, AgentRole.BUILD_AGENT),
                null, null);
            fail("Expected provider failure");
        } catch (IllegalStateException expected) {
            assertEquals("simulated failure", expected.getMessage());
            assertEquals(2, provider.prompts.size());
        }
    }

    @Test public void boundsLargeAgentOutputsBeforePassingThemDownstream() throws Exception {
        FakeProvider provider = new FakeProvider() {
            @Override public String generate(String systemPrompt, List<ChatTurn> turns,
                                             CancellationToken cancellation) {
                prompts.add(systemPrompt);
                userInputs.add(turns.get(0).getContent());
                char[] chars = new char[9000];
                java.util.Arrays.fill(chars, 'x');
                return new String(chars);
            }
        };
        AgentOrchestrator.RunResult result = new AgentOrchestrator(provider).run(
            "Bound output test",
            Arrays.asList(AgentRole.PLANNER, AgentRole.REVIEWER), null, null);
        String first = result.getOutputs().get(0).getContent();
        assertTrue(first.length() < 6100);
        assertTrue(first.endsWith("[Agent output truncated to keep downstream context bounded.]"));
        assertTrue(first.contains("\n[Agent output truncated"));
        assertTrue(provider.userInputs.get(1).length() < 7000);
    }

    @Test public void rejectsEmptyBriefAndUnavailableProvider() throws Exception {
        FakeProvider provider = new FakeProvider();
        AgentOrchestrator orchestrator = new AgentOrchestrator(provider);
        try {
            orchestrator.run("  ", Arrays.asList(AgentRole.PLANNER), null, null);
            fail("Expected empty brief rejection");
        } catch (IllegalArgumentException expected) {
            assertTrue(expected.getMessage().contains("empty"));
        }
        ModelProvider unavailable = new FakeProvider() {
            @Override public boolean isReady() { return false; }
        };
        try {
            new AgentOrchestrator(unavailable).run(
                "Valid brief", Arrays.asList(AgentRole.PLANNER), null, null);
            fail("Expected unavailable provider rejection");
        } catch (IllegalStateException expected) {
            assertTrue(expected.getMessage().contains("not ready"));
        }
    }

    @Test public void rejectsNullRolesBeforeCallingProvider() throws Exception {
        FakeProvider provider = new FakeProvider();
        try {
            new AgentOrchestrator(provider).run(
                "Null role test", Arrays.asList(AgentRole.PLANNER, null), null, null);
            fail("Expected null role rejection");
        } catch (IllegalArgumentException expected) {
            assertTrue(expected.getMessage().contains("null role"));
            assertTrue(provider.prompts.isEmpty());
        }
    }

    @Test public void honorsCancellationBeforeFirstRole() throws Exception {
        FakeProvider provider = new FakeProvider();
        AgentOrchestrator.Cancellation cancelled = new AgentOrchestrator.Cancellation() {
            @Override public boolean isCancellationRequested() { return true; }
        };
        try {
            new AgentOrchestrator(provider).run(
                "Cancellation test",
                Arrays.asList(AgentRole.PLANNER, AgentRole.REVIEWER), cancelled, null);
            fail("Expected cancellation");
        } catch (InterruptedException expected) {
            assertTrue(provider.prompts.isEmpty());
        }
    }

    @Test public void discardsResponseWhenCancelledDuringInference() throws Exception {
        final boolean[] cancelled = {false};
        FakeProvider provider = new FakeProvider() {
            @Override public String generate(String systemPrompt, List<ChatTurn> turns,
                                             CancellationToken token) {
                prompts.add(systemPrompt);
                cancelled[0] = true;
                return "late response";
            }
        };
        AgentOrchestrator.Cancellation token = new AgentOrchestrator.Cancellation() {
            @Override public boolean isCancellationRequested() { return cancelled[0]; }
        };
        final boolean[] completed = {false};
        AgentOrchestrator.Listener listener = new AgentOrchestrator.Listener() {
            @Override public void onAgentStarted(AgentRole role, int index, int total) { }
            @Override public void onAgentCompleted(AgentRole role, String output) {
                fail("Cancelled response must not be published");
            }
            @Override public void onPipelineCompleted(AgentOrchestrator.RunResult result) {
                completed[0] = true;
            }
            @Override public void onError(AgentRole role, Exception error) {
                fail("Cancellation is not a provider error");
            }
        };
        try {
            new AgentOrchestrator(provider).run(
                "Cancel during inference", Arrays.asList(AgentRole.PLANNER), token, listener);
            fail("Expected cancellation");
        } catch (InterruptedException expected) {
            assertFalse(completed[0]);
            assertEquals(1, provider.prompts.size());
        }
    }
}
