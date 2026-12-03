package com.pedidos360.messagingadmin.service;

import com.pedidos360.messagingadmin.dto.MessagingDtos.KafkaGroupInfo;
import com.pedidos360.messagingadmin.dto.MessagingDtos.KafkaTopicInfo;
import com.pedidos360.messagingadmin.dto.MessagingDtos.NewKafkaTopic;
import com.pedidos360.messagingadmin.dto.MessagingDtos.NodeInfo;
import com.pedidos360.messagingadmin.dto.MessagingDtos.ResetOffsets;
import com.pedidos360.messagingadmin.dto.MessagingDtos.UpdateTopicConfig;
import lombok.RequiredArgsConstructor;
import org.apache.kafka.clients.admin.AdminClient;
import org.apache.kafka.clients.admin.AlterConfigOp;
import org.apache.kafka.clients.admin.Config;
import org.apache.kafka.clients.admin.ConfigEntry;
import org.apache.kafka.clients.admin.ConsumerGroupDescription;
import org.apache.kafka.clients.admin.ConsumerGroupListing;
import org.apache.kafka.clients.admin.ListOffsetsResult.ListOffsetsResultInfo;
import org.apache.kafka.clients.admin.NewPartitions;
import org.apache.kafka.clients.admin.NewTopic;
import org.apache.kafka.clients.admin.OffsetSpec;
import org.apache.kafka.clients.admin.TopicDescription;
import org.apache.kafka.clients.consumer.OffsetAndMetadata;
import org.apache.kafka.common.KafkaFuture;
import org.apache.kafka.common.Node;
import org.apache.kafka.common.TopicPartition;
import org.apache.kafka.common.config.ConfigResource;
import org.apache.kafka.common.config.TopicConfig;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.stream.Collectors;

/** Estado y operaciones administrativas de Kafka (EP5) usando AdminClient. */
@Service
@RequiredArgsConstructor
public class KafkaAdminService {

    private final AdminClient adminClient;

    public List<KafkaTopicInfo> topics() throws Exception {
        Set<String> names = adminClient.listTopics().names().get();
        if (names.isEmpty()) {
            return List.of();
        }
        Map<String, KafkaFuture<TopicDescription>> futures = adminClient.describeTopics(names).topicNameValues();
        Map<String, TopicDescription> descriptions = new HashMap<>();
        for (Map.Entry<String, KafkaFuture<TopicDescription>> entry : futures.entrySet()) {
            descriptions.put(entry.getKey(), entry.getValue().get());
        }

        Map<String, Config> configs = topicConfigs(names);

        List<KafkaTopicInfo> result = new ArrayList<>();
        for (String name : names) {
            TopicDescription description = descriptions.get(name);
            int partitions = description == null ? 0 : description.partitions().size();
            int replicas = 0;
            if (description != null && !description.partitions().isEmpty()) {
                replicas = description.partitions().get(0).replicas().size();
            }
            Config config = configs.get(name);
            result.add(new KafkaTopicInfo(
                    name,
                    partitions,
                    replicas,
                    longValue(config, TopicConfig.RETENTION_MS_CONFIG),
                    stringValue(config, TopicConfig.CLEANUP_POLICY_CONFIG),
                    intValue(config, TopicConfig.MIN_IN_SYNC_REPLICAS_CONFIG)));
        }
        result.sort(Comparator.comparing(KafkaTopicInfo::name));
        return result;
    }

    public List<KafkaGroupInfo> consumerGroups() throws Exception {
        Collection<ConsumerGroupListing> listing = adminClient.listConsumerGroups().all().get();
        List<String> groupIds = listing.stream().map(ConsumerGroupListing::groupId).toList();
        if (groupIds.isEmpty()) {
            return List.of();
        }

        Map<String, ConsumerGroupDescription> descriptions =
                adminClient.describeConsumerGroups(groupIds).all().get();
        List<KafkaGroupInfo> result = new ArrayList<>();

        for (String groupId : groupIds) {
            ConsumerGroupDescription group = descriptions.get(groupId);
            if (group == null) {
                continue;
            }

            Map<TopicPartition, OffsetAndMetadata> committed = adminClient
                    .listConsumerGroupOffsets(groupId)
                    .partitionsToOffsetAndMetadata()
                    .get();

            List<TopicPartition> partitions = new ArrayList<>(committed.keySet());
            Map<TopicPartition, ListOffsetsResultInfo> ends = partitions.isEmpty()
                    ? Map.of()
                    : adminClient.listOffsets(
                            partitions.stream().collect(java.util.stream.Collectors.toMap(
                                    tp -> tp, tp -> OffsetSpec.latest())))
                            .all()
                            .get();

            long lag = 0;
            for (TopicPartition partition : partitions) {
                OffsetAndMetadata offset = committed.get(partition);
                ListOffsetsResultInfo end = ends.get(partition);
                if (offset != null && end != null) {
                    lag += Math.max(0L, end.offset() - offset.offset());
                }
            }

            List<String> topics = partitions.stream()
                    .map(TopicPartition::topic)
                    .distinct()
                    .sorted()
                    .toList();

            result.add(new KafkaGroupInfo(
                    groupId,
                    group.state() == null ? "UNKNOWN" : group.state().toString(),
                    group.members().size(),
                    lag,
                    topics));
        }

        result.sort(Comparator.comparing(KafkaGroupInfo::groupId));
        return result;
    }

    public List<NodeInfo> brokers() throws Exception {
        Collection<Node> nodes = adminClient.describeCluster().nodes().get();
        return nodes.stream()
                .sorted(Comparator.comparingInt(Node::id))
                .map(node -> new NodeInfo(
                        node.id() + " · " + node.host() + ":" + node.port(), "broker", true))
                .toList();
    }

    public void createTopic(NewKafkaTopic request) throws Exception {
        adminClient.createTopics(List.of(new NewTopic(
                        request.name(),
                        request.partitions(),
                        (short) request.replicationFactor())))
                .all()
                .get();
    }

    public void deleteTopic(String name) throws Exception {
        adminClient.deleteTopics(List.of(name)).all().get();
    }

    /** Actualiza retencion y/o cleanup.policy de un topico existente (incrementalAlterConfigs). */
    public void updateTopicConfig(String name, UpdateTopicConfig request) throws Exception {
        List<AlterConfigOp> ops = new ArrayList<>();
        if (request.retentionMs() != null) {
            ops.add(new AlterConfigOp(
                    new ConfigEntry(TopicConfig.RETENTION_MS_CONFIG, String.valueOf(request.retentionMs())),
                    AlterConfigOp.OpType.SET));
        }
        if (request.cleanupPolicy() != null && !request.cleanupPolicy().isBlank()) {
            ops.add(new AlterConfigOp(
                    new ConfigEntry(TopicConfig.CLEANUP_POLICY_CONFIG, request.cleanupPolicy()),
                    AlterConfigOp.OpType.SET));
        }
        if (ops.isEmpty()) {
            throw new IllegalArgumentException("Indica retentionMs y/o cleanupPolicy");
        }
        ConfigResource resource = new ConfigResource(ConfigResource.Type.TOPIC, name);
        adminClient.incrementalAlterConfigs(Map.of(resource, ops)).all().get();
    }

    /** Aumenta el numero de particiones de un topico (Kafka no permite reducirlas). */
    public void increasePartitions(String name, int totalPartitions) throws Exception {
        adminClient.createPartitions(Map.of(name, NewPartitions.increaseTo(totalPartitions))).all().get();
    }

    /**
     * Elimina un consumer group. Kafka solo lo permite si el grupo no tiene
     * consumidores activos (estado EMPTY); si no, responde GroupNotEmptyException.
     */
    public void deleteConsumerGroup(String groupId) throws Exception {
        adminClient.deleteConsumerGroups(List.of(groupId)).all().get();
    }

    /**
     * Reinicia los offsets de un grupo al inicio (earliest) o al final (latest)
     * de cada particion. Igual que kafka-consumer-groups --reset-offsets, exige
     * que el grupo este detenido (sin miembros activos).
     */
    public Map<String, Long> resetConsumerGroupOffsets(String groupId, ResetOffsets request) throws Exception {
        String to = request.to() == null ? "" : request.to().trim().toLowerCase();
        OffsetSpec spec = switch (to) {
            case "earliest" -> OffsetSpec.earliest();
            case "latest" -> OffsetSpec.latest();
            default -> throw new IllegalArgumentException("'to' debe ser 'earliest' o 'latest'");
        };

        ConsumerGroupDescription group = adminClient.describeConsumerGroups(List.of(groupId))
                .all().get().get(groupId);
        if (group != null && !group.members().isEmpty()) {
            throw new IllegalStateException("El grupo " + groupId + " tiene " + group.members().size()
                    + " consumidor(es) activos; detenlos antes de reiniciar los offsets");
        }

        List<TopicPartition> partitions = targetPartitions(groupId, request.topic());
        if (partitions.isEmpty()) {
            throw new IllegalArgumentException("El grupo " + groupId + " no tiene particiones para reiniciar");
        }

        Map<TopicPartition, ListOffsetsResultInfo> targets = adminClient.listOffsets(
                        partitions.stream().collect(Collectors.toMap(tp -> tp, tp -> spec)))
                .all()
                .get();

        Map<TopicPartition, OffsetAndMetadata> newOffsets = new HashMap<>();
        Map<String, Long> summary = new TreeMap<>();
        targets.forEach((tp, info) -> {
            newOffsets.put(tp, new OffsetAndMetadata(info.offset()));
            summary.put(tp.toString(), info.offset());
        });

        adminClient.alterConsumerGroupOffsets(groupId, newOffsets).all().get();
        return summary;
    }

    /** Particiones a reiniciar: las de un topico concreto o las ya confirmadas por el grupo. */
    private List<TopicPartition> targetPartitions(String groupId, String topic) throws Exception {
        if (topic != null && !topic.isBlank()) {
            TopicDescription description = adminClient.describeTopics(List.of(topic))
                    .topicNameValues().get(topic).get();
            return description.partitions().stream()
                    .map(p -> new TopicPartition(topic, p.partition()))
                    .toList();
        }
        return new ArrayList<>(adminClient.listConsumerGroupOffsets(groupId)
                .partitionsToOffsetAndMetadata().get().keySet());
    }

    private Map<String, Config> topicConfigs(Collection<String> names) throws Exception {
        List<ConfigResource> resources = names.stream()
                .map(name -> new ConfigResource(ConfigResource.Type.TOPIC, name))
                .toList();
        Map<ConfigResource, Config> described = adminClient.describeConfigs(resources).all().get();
        Map<String, Config> byName = new HashMap<>();
        described.forEach((resource, config) -> byName.put(resource.name(), config));
        return byName;
    }

    private String stringValue(Config config, String key) {
        if (config == null) {
            return null;
        }
        ConfigEntry entry = config.get(key);
        return entry == null ? null : entry.value();
    }

    private Long longValue(Config config, String key) {
        String value = stringValue(config, key);
        try {
            return value == null ? null : Long.valueOf(value);
        } catch (NumberFormatException ex) {
            return null;
        }
    }

    private Integer intValue(Config config, String key) {
        Long value = longValue(config, key);
        return value == null ? null : value.intValue();
    }
}
