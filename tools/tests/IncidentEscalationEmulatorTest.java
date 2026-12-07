import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.firestore.v1.BeginTransactionRequest;
import com.google.firestore.v1.CommitRequest;
import com.google.firestore.v1.FirestoreGrpc;
import com.google.firestore.v1.GetDocumentRequest;
import com.google.protobuf.ByteString;
import com.google.protobuf.util.JsonFormat;

import io.grpc.ManagedChannel;
import io.grpc.Metadata;
import io.grpc.StatusRuntimeException;
import io.grpc.netty.NettyChannelBuilder;
import io.grpc.stub.MetadataUtils;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

/** Run against the local emulator with its JAR and Gson on the classpath and an M4A fixture. */
class IncidentEscalationEmulatorTest {
    private static final String HOST = "http://127.0.0.1:8188/v1/";
    private static final String DB = "projects/demo-safesasti-escalation/databases/(default)";
    private static final String DOCS = DB + "/documents";
    private static final String RUN = UUID.randomUUID().toString().substring(0, 8);
    private static final String OWNER = "owner-" + RUN;
    private static final String OTHER = "other-" + RUN;
    private static final String INACTIVE = "inactive-" + RUN;
    private static final String DISPATCHER = "dispatcher-" + RUN;
    private static final String ADMIN = "owner";
    private static final String HIGH = "ASSISTANCE_DELAYED";
    private static final String CRITICAL = "IMMEDIATE_THREAT_TO_LIFE";
    private static final Gson JSON = new Gson();
    private static final HttpClient HTTP = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(5)).build();
    private static final ManagedChannel CHANNEL = NettyChannelBuilder.forAddress("127.0.0.1", 8188)
            .usePlaintext().build();
    private static byte[] audio;
    private static int passed;
    private static int failed;

    public static void main(String[] args) throws Exception {
        audio = Files.readAllBytes(Path.of(args[0]));
        check(audio.length > 0 && audio.length <= 262144, "Audio fixture size");
        seed("users/" + OWNER, Map.of("accountStatus", string("active")));
        seed("users/" + OTHER, Map.of("accountStatus", string("active")));
        seed("users/" + INACTIVE, Map.of("accountStatus", string("inactive")));
        seed("dispatchers/" + DISPATCHER, Map.of("fullName", string("Test dispatcher")));

        run("05 standalone history", () -> {
            String report = seedReport("05", OWNER, "pending", null);
            denied(commit(OWNER, null, List.of(writes(report, "request", OWNER, HIGH, false, null).get(1))));
            verifyUnchanged(report, "request");
        });
        run("06 standalone summary", () -> {
            String report = seedReport("06", OWNER, "pending", null);
            denied(commit(OWNER, null, List.of(writes(report, "request", OWNER, HIGH, false, null).get(0))));
            verifyUnchanged(report, "request");
        });
        run("07 owner audio read", () -> {
            String report = seedExisting("07", true);
            denied(get(audioPath(report, "existing"), OWNER, null));
        });
        run("08A owner history delete", () -> {
            String report = seedExisting("08a", false);
            denied(send("DELETE", DOCS + "/" + entryPath(report, "existing"), OWNER, null));
            ok(get(entryPath(report, "existing"), ADMIN, null));
        });
        run("08B dispatcher history delete", () -> {
            String report = seedExisting("08b", false);
            denied(send("DELETE", DOCS + "/" + entryPath(report, "existing"), DISPATCHER, null));
            ok(get(entryPath(report, "existing"), ADMIN, null));
        });
        run("10 dispatcher audio read", () -> {
            String report = seedExisting("10", true);
            check(fields(ok(get(audioPath(report, "existing"), DISPATCHER, null)))
                    .getAsJsonObject("audioData").get("bytesValue").getAsString()
                    .equals(Base64.getEncoder().encodeToString(audio)), "Audio contents changed");
        });
        run("11 standalone audio create", () -> {
            String report = seedExisting("11", true);
            // Create the same rule-valid audio against an existing history entry with no stored file.
            ok(send("DELETE", DOCS + "/" + audioPath(report, "existing"), ADMIN, null));
            denied(commit(OWNER, null, List.of(audioWrite(report, "existing"))));
            missing(get(audioPath(report, "existing"), ADMIN, null));
        });
        run("12 owner history edit", () -> {
            String report = seedExisting("12", false);
            String path = entryPath(report, "existing");
            denied(commit(OWNER, null, List.of(update(path, Map.of("reason", string("OTHER")),
                    List.of("reason"), List.of(), true))));
            check("ASSISTANCE_DELAYED".equals(value(fields(ok(get(path, ADMIN, null))), "reason", "stringValue")),
                    "History reason changed");
        });
        run("Atomic creation without audio", () -> {
            String report = seedReport("no-audio", OWNER, "pending", null);
            ok(submit(report, "first", OWNER, HIGH, false));
            verifyCommitted(report, "first", 1, false);
        });
        run("Atomic creation with audio", () -> {
            String report = seedReport("with-audio", OWNER, "responding", null);
            ok(submit(report, "first", OWNER, "ADDITIONAL_CASUALTIES", true));
            verifyCommitted(report, "first", 1, true);
        });
        run("Atomic rollback when declared audio is missing", () -> {
            String report = seedReport("rollback", OWNER, "pending", null);
            denied(commit(OWNER, null, writes(report, "first", OWNER, HIGH, true, null).subList(0, 2)));
            verifyUnchanged(report, "first");
        });
        run("Dispatcher atomic acknowledgment and repeat protection", () -> {
            String report = seedExisting("ack", false);
            String path = entryPath(report, "existing");
            String transaction = begin(DISPATCHER);
            JsonObject previous = currentSummary(fields(ok(get(report, DISPATCHER, transaction))));
            ok(get(path, DISPATCHER, transaction));
            JsonObject next = previous.deepCopy();
            next.add("unacknowledgedCount", JSON.toJsonTree(integer(0)));
            next.add("lastAcknowledgedEscalationId", JSON.toJsonTree(string("existing")));
            List<Object> updates = List.of(
                    update(report, Map.of("escalationSummary", Map.of("mapValue", Map.of("fields", next))),
                            List.of("escalationSummary"), List.of(), true),
                    update(path, Map.of("acknowledgedBy", string(DISPATCHER)),
                            List.of("acknowledgedBy"), List.of("acknowledgedAt"), true));
            ok(commit(DISPATCHER, transaction, updates));
            denied(commit(DISPATCHER, null, updates));
            JsonObject actual = currentSummary(fields(ok(get(report, ADMIN, null))));
            check(number(actual, "count") == 1 && number(actual, "unacknowledgedCount") == 0,
                    "Acknowledgment counters");
            check(previous.get("lastEscalatedAt").equals(actual.get("lastEscalatedAt")),
                    "Acknowledgment changed cooldown");
            JsonObject acknowledged = fields(ok(get(path, ADMIN, null)));
            check(DISPATCHER.equals(value(acknowledged, "acknowledgedBy", "stringValue"))
                    && acknowledged.has("acknowledgedAt"), "Acknowledgment metadata");
        });
        run("Owner and active-account enforcement", () -> {
            String owned = seedReport("ownership", OWNER, "pending", null);
            denied(get(owned, OTHER, null));
            denied(commit(OTHER, null, writes(owned, "other", OTHER, HIGH, false, null)));
            verifyUnchanged(owned, "other");
            String inactive = seedReport("inactive", INACTIVE, "pending", null);
            denied(commit(INACTIVE, null, writes(inactive, "inactive", INACTIVE, HIGH, false, null)));
            verifyUnchanged(inactive, "inactive");
        });
        run("Reason and priority consistency", () -> {
            String report = seedReport("mapping", OWNER, "pending", null);
            List<Object> writes = writes(report, "first", OWNER, HIGH, false, null);
            JsonArray payload = JSON.toJsonTree(writes).getAsJsonArray();
            payload.get(1).getAsJsonObject().getAsJsonObject("update").getAsJsonObject("fields")
                    .add("priority", JSON.toJsonTree(string("URGENT")));
            denied(commit(OWNER, null, payload));
            verifyUnchanged(report, "first");
        });
        run("Duplicate request and no-write retry", () -> {
            String report = seedReport("duplicate", OWNER, "pending", null);
            ok(submit(report, "first", OWNER, HIGH, false));
            String transaction = begin(OWNER);
            ok(get(report, OWNER, transaction));
            JsonObject existing = fields(ok(get(entryPath(report, "first"), OWNER, transaction)));
            ok(get("users/" + OWNER, OWNER, transaction));
            check(HIGH.equals(value(existing, "reason", "stringValue")), "Existing request mismatch");
            ok(commit(OWNER, transaction, List.of()));
            Response duplicate = commit(OWNER, null, writes(report, "first", OWNER, HIGH, false, null));
            check(List.of("PERMISSION_DENIED", "ALREADY_EXISTS", "FAILED_PRECONDITION")
                    .contains(duplicate.errorStatus()), "Duplicate write: " + duplicate);
            verifyCommitted(report, "first", 1, false);
        });
        run("Concurrent transactions", () -> {
            String report = seedReport("race", OWNER, "pending", null);
            String first = begin(OWNER);
            String second = begin(OWNER);
            List<Object> firstWrites = prepare(report, "a", OWNER, HIGH, true, first);
            List<Object> secondWrites = prepare(report, "b", OWNER, HIGH, true, second);
            var a = CompletableFuture.supplyAsync(() -> commit(OWNER, first, firstWrites));
            var b = CompletableFuture.supplyAsync(() -> commit(OWNER, second, secondWrites));
            Response ar = a.join();
            Response br = b.join();
            // The emulator can abort both contenders on lock upgrade. Retry as the Android SDK does.
            Response firstResult = ar;
            Response secondResult = br;
            var aRetry = CompletableFuture.supplyAsync(() -> retryAborted(report, "a", firstResult, 50));
            var bRetry = CompletableFuture.supplyAsync(() -> retryAborted(report, "b", secondResult, 350));
            ar = aRetry.join();
            br = bRetry.join();
            check(ar.success() != br.success(), "Expected one winner: " + ar + " / " + br);
            Response loser = ar.success() ? br : ar;
            check(List.of("ABORTED", "FAILED_PRECONDITION", "PERMISSION_DENIED")
                    .contains(loser.errorStatus()), "Unexpected losing transaction: " + loser);
            verifyCommitted(report, ar.success() ? "a" : "b", 1, true);
            missing(get(entryPath(report, ar.success() ? "b" : "a"), ADMIN, null));
            missing(get(audioPath(report, ar.success() ? "b" : "a"), ADMIN, null));
        });
        run("Progressive cooldown 30/60/120/180/300 and cap", () -> {
            int[] waits = {30, 60, 120, 180, 300, 300};
            for (int i = 0; i < waits.length; i++) {
                int count = i + 1;
                int seconds = waits[i];
                JsonObject earlySummary = oldSummary(count, seconds - 8, null);
                String early = seedReport("early-" + count, OWNER, "pending", earlySummary);
                denied(submit(early, "next", OWNER, "SITUATION_WORSENING", false));
                missing(get(entryPath(early, "next"), ADMIN, null));
                check(number(currentSummary(fields(ok(get(early, ADMIN, null)))), "count") == count,
                        "Blocked request advanced count");
                String ready = seedReport("ready-" + count, OWNER, "pending", oldSummary(count, seconds + 2, null));
                ok(submit(ready, "next", OWNER, HIGH, false));
                verifyCommitted(ready, "next", count + 1, false);
            }
        });
        run("Critical bypass and independent 15-second interval", () -> {
            String report = seedReport("critical", OWNER, "pending", oldSummary(5, 2, null));
            denied(submit(report, "high", OWNER, HIGH, false));
            ok(submit(report, "critical", OWNER, CRITICAL, false));
            verifyCommitted(report, "critical", 6, false);
            check(currentSummary(fields(ok(get(report, ADMIN, null)))).has("lastCriticalAt"),
                    "Critical timestamp missing");
            denied(submit(report, "repeat", OWNER, CRITICAL, false));
            missing(get(entryPath(report, "repeat"), ADMIN, null));
            String ready = seedReport("critical-ready", OWNER, "responding", oldSummary(6, 2, 17));
            ok(submit(ready, "repeat", OWNER, CRITICAL, false));
            verifyCommitted(ready, "repeat", 7, false);
        });
        run("Resolved incident restriction", () -> {
            String report = seedReport("resolved", OWNER, "resolved", null);
            denied(submit(report, "high", OWNER, HIGH, false));
            denied(submit(report, "critical", OWNER, CRITICAL, true));
            verifyUnchanged(report, "high");
            verifyUnchanged(report, "critical");
        });
        run("Reporter tracking latest and unresolved queries", () -> {
            String pending = seedReport("tracking-pending", OWNER, "pending", null);
            String responding = seedReport("tracking-responding", OWNER, "responding", null);
            String resolved = seedReport("tracking-resolved", OWNER, "resolved", null);
            seedReport("tracking-other", OTHER, "pending", null);
            JsonArray newest = query(OWNER, false);
            check(newest.size() == 1 && name(newest.get(0).getAsJsonObject().getAsJsonObject("document"))
                    .equals(DOCS + "/" + resolved), "Latest result");
            JsonArray unresolved = query(OWNER, true);
            List<String> names = new ArrayList<>();
            for (var row : unresolved) {
                JsonObject doc = row.getAsJsonObject().getAsJsonObject("document");
                if (doc != null) {
                    check(OWNER.equals(value(fields(doc), "reporterUid", "stringValue")), "Foreign report returned");
                    names.add(name(doc));
                }
            }
            check(names.contains(DOCS + "/" + pending) && names.contains(DOCS + "/" + responding)
                    && !names.contains(DOCS + "/" + resolved), "Unresolved result");
        });
        System.out.printf("RESULT: %d passed, %d failed%n", passed, failed);
        CHANNEL.shutdownNow();
        if (failed > 0) {
            System.exit(1);
        }
    }

    private static String seedExisting(String scenario, boolean withAudio) {
        JsonObject summary = oldSummary(1, 40, null);
        summary.add("lastEscalationId", JSON.toJsonTree(string("existing")));
        String report = seedReport(scenario, OWNER, "pending", summary);
        Map<String, Object> entry = new java.util.HashMap<>(entry(OWNER, HIGH, 1, withAudio));
        entry.put("createdAt", timestamp(Instant.now().minusSeconds(40)));
        seed(entryPath(report, "existing"), entry);
        if (withAudio) {
            Map<String, Object> recording = new java.util.HashMap<>(audioFields());
            recording.put("createdAt", timestamp(Instant.now().minusSeconds(40)));
            seed(audioPath(report, "existing"), recording);
        }
        return report;
    }

    private static String seedReport(String scenario, String owner, String status, JsonObject summary) {
        String path = "reports/" + RUN + "-" + scenario;
        Map<String, Object> fields = new java.util.HashMap<>(Map.of("reporterUid", string(owner),
                "status", string(status), "createdAt", timestamp(Instant.now()),
                "emergencyType", string("MEDICAL"), "isTest", Map.of("booleanValue", true)));
        if (summary != null) {
            fields.put("escalationSummary", Map.of("mapValue", Map.of("fields", summary)));
        }
        seed(path, fields);
        return path;
    }

    private static JsonObject oldSummary(int count, int elapsedSeconds, Integer criticalAge) {
        JsonObject result = JSON.toJsonTree(Map.of("count", integer(count),
                "unacknowledgedCount", integer(count), "lastEscalationId", string("previous"),
                "lastPriority", string("HIGH"),
                "lastEscalatedAt", timestamp(Instant.now().minusSeconds(elapsedSeconds)))).getAsJsonObject();
        if (criticalAge != null) {
            result.add("lastCriticalAt", JSON.toJsonTree(timestamp(Instant.now().minusSeconds(criticalAge))));
        }
        return result;
    }

    private static void seed(String path, Map<String, Object> fields) {
        ok(send("PATCH", DOCS + "/" + path, ADMIN, Map.of("fields", fields)));
    }

    private static Response submit(String report, String id, String uid, String reason, boolean withAudio) {
        String transaction = begin(uid);
        return commit(uid, transaction, prepare(report, id, uid, reason, withAudio, transaction));
    }

    private static Response retryAborted(String report, String id, Response response, long delayMillis) {
        for (int attempt = 0; attempt < 4 && "ABORTED".equals(response.errorStatus()); attempt++) {
            try {
                Thread.sleep(delayMillis * (attempt + 1));
            } catch (InterruptedException interrupted) {
                Thread.currentThread().interrupt();
                throw new IllegalStateException(interrupted);
            }
            response = submit(report, id, OWNER, HIGH, true);
        }
        return response;
    }

    private static List<Object> prepare(String report, String id, String uid, String reason,
                                        boolean withAudio, String transaction) {
        JsonObject parent = fields(ok(get(report, uid, transaction)));
        missing(get(entryPath(report, id), uid, transaction));
        ok(get("users/" + uid, uid, transaction));
        return writes(report, id, uid, reason, withAudio, currentSummary(parent));
    }

    private static List<Object> writes(String report, String id, String uid, String reason,
                                       boolean withAudio, JsonObject previous) {
        JsonObject next = previous == null ? new JsonObject() : previous.deepCopy();
        long count = number(next, "count") + 1;
        next.add("count", JSON.toJsonTree(integer(count)));
        next.add("unacknowledgedCount", JSON.toJsonTree(integer(number(next, "unacknowledgedCount") + 1)));
        next.add("lastEscalationId", JSON.toJsonTree(string(id)));
        next.add("lastPriority", JSON.toJsonTree(string(priority(reason))));
        List<String> timestamps = new ArrayList<>(List.of("escalationSummary.lastEscalatedAt"));
        if (CRITICAL.equals(reason)) {
            timestamps.add("escalationSummary.lastCriticalAt");
        }
        List<Object> writes = new ArrayList<>();
        writes.add(update(report, Map.of("escalationSummary", Map.of("mapValue", Map.of("fields", next))),
                List.of("escalationSummary"), timestamps, true));
        writes.add(update(entryPath(report, id), entry(uid, reason, count, withAudio),
                List.of(), List.of("createdAt"), false));
        if (withAudio) {
            writes.add(audioWrite(report, id));
        }
        return writes;
    }

    private static Map<String, Object> entry(String uid, String reason, long count, boolean hasAudio) {
        return Map.of("reporterUid", string(uid), "reason", string(reason),
                "priority", string(priority(reason)), "sequence", integer(count),
                "hasAudio", Map.of("booleanValue", hasAudio));
    }

    private static Object audioWrite(String report, String id) {
        return update(audioPath(report, id), audioFields(), List.of(), List.of("createdAt"), false);
    }

    private static Map<String, Object> audioFields() {
        return Map.of("audioData", Map.of("bytesValue", Base64.getEncoder().encodeToString(audio)),
                "sizeBytes", integer(audio.length), "mimeType", string("audio/mp4"));
    }

    private static Object update(String path, Map<String, ?> fields, List<String> mask,
                                 List<String> timestamps, boolean exists) {
        Map<String, Object> write = new java.util.HashMap<>();
        write.put("update", Map.of("name", DOCS + "/" + path, "fields", fields));
        write.put("currentDocument", Map.of("exists", exists));
        if (!mask.isEmpty()) {
            write.put("updateMask", Map.of("fieldPaths", mask));
        }
        if (!timestamps.isEmpty()) {
            write.put("updateTransforms", timestamps.stream().map(field ->
                    Map.of("fieldPath", field, "setToServerValue", "REQUEST_TIME")).toList());
        }
        return write;
    }

    private static void verifyCommitted(String report, String id, long count, boolean withAudio) {
        JsonObject summary = currentSummary(fields(ok(get(report, ADMIN, null))));
        JsonObject history = fields(ok(get(entryPath(report, id), ADMIN, null)));
        check(number(summary, "count") == count && number(history, "sequence") == count,
                "Summary and entry count mismatch");
        check(id.equals(value(summary, "lastEscalationId", "stringValue")), "Latest ID mismatch");
        check(summary.get("lastEscalatedAt").equals(history.get("createdAt")), "Server time mismatch");
        check(history.getAsJsonObject("hasAudio").get("booleanValue").getAsBoolean() == withAudio,
                "Audio flag mismatch");
        Response storedAudio = get(audioPath(report, id), ADMIN, null);
        if (withAudio) {
            check(fields(ok(storedAudio)).get("createdAt").equals(history.get("createdAt")),
                    "Audio server time mismatch");
        } else {
            missing(storedAudio);
        }
    }

    private static void verifyUnchanged(String report, String id) {
        check(currentSummary(fields(ok(get(report, ADMIN, null)))) == null, "Unexpected parent summary");
        missing(get(entryPath(report, id), ADMIN, null));
        missing(get(audioPath(report, id), ADMIN, null));
    }

    private static JsonArray query(String uid, boolean unresolved) {
        Object owner = filter("reporterUid", "EQUAL", string(uid));
        Object where = unresolved ? Map.of("compositeFilter", Map.of("op", "AND", "filters",
                List.of(owner, filter("status", "IN", Map.of("arrayValue",
                        Map.of("values", List.of(string("pending"), string("responding")))))))) : owner;
        Map<String, Object> query = new java.util.HashMap<>(Map.of(
                "from", List.of(Map.of("collectionId", "reports")), "where", where,
                "orderBy", List.of(Map.of("field", Map.of("fieldPath", "createdAt"), "direction", "DESCENDING"))));
        if (!unresolved) {
            query.put("limit", 1);
        }
        Response response = send("POST", DOCS + ":runQuery", uid, Map.of("structuredQuery", query));
        check(response.success(), response.toString());
        return JsonParser.parseString(response.body()).getAsJsonArray();
    }

    private static Object filter(String field, String op, Object value) {
        return Map.of("fieldFilter", Map.of("field", Map.of("fieldPath", field), "op", op, "value", value));
    }

    private static String begin(String uid) {
        return Base64.getEncoder().encodeToString(stub(uid).beginTransaction(
                BeginTransactionRequest.newBuilder().setDatabase(DB).build()).getTransaction().toByteArray());
    }

    private static Response commit(String uid, String transaction, Object writes) {
        if (transaction == null) {
            return send("POST", DOCS + ":commit", uid, Map.of("writes", writes));
        }
        CommitRequest.Builder request = CommitRequest.newBuilder().setDatabase(DB);
        try {
            JsonFormat.parser().merge(JSON.toJson(Map.of("transaction", transaction, "writes", writes)), request);
            return grpcResponse(stub(uid).commit(request.build()));
        } catch (StatusRuntimeException failure) {
            return grpcFailure(failure);
        } catch (com.google.protobuf.InvalidProtocolBufferException failure) {
            throw new IllegalArgumentException(failure);
        }
    }

    private static Response get(String path, String uid, String transaction) {
        if (transaction == null) {
            return send("GET", DOCS + "/" + path, uid, null);
        }
        try {
            return grpcResponse(stub(uid).getDocument(GetDocumentRequest.newBuilder()
                    .setName(DOCS + "/" + path)
                    .setTransaction(ByteString.copyFrom(Base64.getDecoder().decode(transaction))).build()));
        } catch (StatusRuntimeException failure) {
            return grpcFailure(failure);
        }
    }

    private static FirestoreGrpc.FirestoreBlockingStub stub(String uid) {
        Metadata headers = new Metadata();
        headers.put(Metadata.Key.of("authorization", Metadata.ASCII_STRING_MARSHALLER),
                "Bearer " + token(uid));
        return FirestoreGrpc.newBlockingStub(CHANNEL).withDeadlineAfter(35, TimeUnit.SECONDS)
                .withInterceptors(MetadataUtils.newAttachHeadersInterceptor(headers));
    }

    private static Response grpcResponse(com.google.protobuf.Message response) {
        try {
            return new Response(200, JsonFormat.printer().print(response));
        } catch (com.google.protobuf.InvalidProtocolBufferException failure) {
            throw new IllegalStateException(failure);
        }
    }

    private static Response grpcFailure(StatusRuntimeException failure) {
        String code = failure.getStatus().getCode().name();
        int status = switch (failure.getStatus().getCode()) {
            case PERMISSION_DENIED -> 403;
            case NOT_FOUND -> 404;
            default -> 409;
        };
        return new Response(status, JSON.toJson(Map.of("error", Map.of("status", code,
                "message", failure.getMessage()))));
    }

    private static Response send(String method, String path, String uid, Object body) {
        return sendAsync(method, path, uid, body).join();
    }

    private static CompletableFuture<Response> sendAsync(String method, String path, String uid, Object body) {
        HttpRequest request = HttpRequest.newBuilder(URI.create(HOST + path))
                .timeout(Duration.ofSeconds(35))
                .header("Authorization", "Bearer " + (ADMIN.equals(uid) ? "owner" : token(uid)))
                .header("Content-Type", "application/json")
                .method(method, body == null ? HttpRequest.BodyPublishers.noBody()
                        : HttpRequest.BodyPublishers.ofString(JSON.toJson(body))).build();
        return HTTP.sendAsync(request, HttpResponse.BodyHandlers.ofString())
                .thenApply(response -> new Response(response.statusCode(), response.body()));
    }

    private static String token(String uid) {
        String project = "demo-safesasti-escalation";
        long now = Instant.now().getEpochSecond();
        Base64.Encoder encoder = Base64.getUrlEncoder().withoutPadding();
        String header = encoder.encodeToString("{\"alg\":\"none\",\"typ\":\"JWT\"}".getBytes(StandardCharsets.UTF_8));
        String payload = encoder.encodeToString(JSON.toJson(Map.of("sub", uid, "user_id", uid,
                "aud", project, "iss", "https://securetoken.google.com/" + project,
                "iat", now, "exp", now + 3600, "firebase", Map.of("sign_in_provider", "custom")))
                .getBytes(StandardCharsets.UTF_8));
        return header + "." + payload + ".";
    }

    private static String priority(String reason) {
        return switch (reason) {
            case "IMMEDIATE_THREAT_TO_LIFE" -> "CRITICAL";
            case "SITUATION_WORSENING", "ADDITIONAL_CASUALTIES" -> "URGENT";
            default -> "HIGH";
        };
    }

    private static String entryPath(String report, String id) { return report + "/escalations/" + id; }
    private static String audioPath(String report, String id) { return entryPath(report, id) + "/audio/recording"; }
    private static Map<String, String> string(String value) { return Map.of("stringValue", value); }
    private static Map<String, String> integer(long value) { return Map.of("integerValue", Long.toString(value)); }
    private static Map<String, String> timestamp(Instant value) { return Map.of("timestampValue", value.toString()); }
    private static JsonObject fields(JsonObject doc) { return doc.getAsJsonObject("fields"); }
    private static String name(JsonObject doc) { return doc.get("name").getAsString(); }

    private static JsonObject currentSummary(JsonObject fields) {
        return fields.has("escalationSummary")
                ? fields.getAsJsonObject("escalationSummary").getAsJsonObject("mapValue")
                    .getAsJsonObject("fields") : null;
    }

    private static String value(JsonObject fields, String field, String type) {
        return fields.getAsJsonObject(field).get(type).getAsString();
    }

    private static long number(JsonObject fields, String field) {
        return fields.has(field) ? Long.parseLong(value(fields, field, "integerValue")) : 0;
    }

    private static JsonObject ok(Response response) {
        check(response.success(), response.toString());
        return JsonParser.parseString(response.body()).getAsJsonObject();
    }

    private static void denied(Response response) {
        check(response.status() == 403 && "PERMISSION_DENIED".equals(response.errorStatus()), response.toString());
    }

    private static void missing(Response response) {
        check(response.status() == 404, "Expected absent document: " + response);
    }

    private static void check(boolean valid, String message) {
        if (!valid) {
            throw new AssertionError(message);
        }
    }

    private static void run(String test, Runnable action) {
        try {
            action.run();
            passed++;
            System.out.println("PASS " + test);
        } catch (Exception | AssertionError failure) {
            failed++;
            System.out.println("FAIL " + test + ": " + failure);
        }
    }

    private record Response(int status, String body) {
        boolean success() { return status >= 200 && status < 300; }
        String errorStatus() {
            return success() ? "" : JsonParser.parseString(body).getAsJsonObject()
                    .getAsJsonObject("error").get("status").getAsString();
        }
    }
}
