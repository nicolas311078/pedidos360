package com.pedidos360.messagingadmin.controller;

import com.pedidos360.messagingadmin.dto.MessagingDtos.KafkaGroupInfo;
import com.pedidos360.messagingadmin.dto.MessagingDtos.KafkaTopicInfo;
import com.pedidos360.messagingadmin.dto.MessagingDtos.NewKafkaTopic;
import com.pedidos360.messagingadmin.dto.MessagingDtos.NodeInfo;
import com.pedidos360.messagingadmin.dto.MessagingDtos.ResetOffsets;
import com.pedidos360.messagingadmin.dto.MessagingDtos.UpdatePartitions;
import com.pedidos360.messagingadmin.dto.MessagingDtos.UpdateTopicConfig;
import com.pedidos360.messagingadmin.service.KafkaAdminService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

/** Expone el estado de Kafka al BFF (ruta /api/kafka/**). */
@RestController
@RequestMapping("/api/kafka")
@RequiredArgsConstructor
public class KafkaController {

    private final KafkaAdminService service;

    @GetMapping("/topics")
    public List<KafkaTopicInfo> topics() throws Exception {
        return service.topics();
    }

    @GetMapping("/consumer-groups")
    public List<KafkaGroupInfo> consumerGroups() throws Exception {
        return service.consumerGroups();
    }

    @GetMapping("/brokers")
    public List<NodeInfo> brokers() throws Exception {
        return service.brokers();
    }

    @PostMapping("/topics")
    public void createTopic(@RequestBody NewKafkaTopic request) throws Exception {
        service.createTopic(request);
    }

    /** Actualiza retencion y/o cleanup.policy de un topico. */
    @PutMapping("/topics/{name}/config")
    public void updateTopicConfig(@PathVariable String name, @RequestBody UpdateTopicConfig request) throws Exception {
        service.updateTopicConfig(name, request);
    }

    /** Aumenta las particiones de un topico. */
    @PutMapping("/topics/{name}/partitions")
    public void increasePartitions(@PathVariable String name, @RequestBody UpdatePartitions request) throws Exception {
        service.increasePartitions(name, request.partitions());
    }

    @DeleteMapping("/topics/{name}")
    public void deleteTopic(@PathVariable String name) throws Exception {
        service.deleteTopic(name);
    }

    /** Elimina un consumer group sin consumidores activos. */
    @DeleteMapping("/consumer-groups/{groupId}")
    public void deleteConsumerGroup(@PathVariable String groupId) throws Exception {
        service.deleteConsumerGroup(groupId);
    }

    /** Reinicia los offsets del grupo a earliest (replay) o latest; devuelve el nuevo offset por particion. */
    @PostMapping("/consumer-groups/{groupId}/reset-offsets")
    public Map<String, Long> resetOffsets(@PathVariable String groupId, @RequestBody ResetOffsets request)
            throws Exception {
        return service.resetConsumerGroupOffsets(groupId, request);
    }
}
