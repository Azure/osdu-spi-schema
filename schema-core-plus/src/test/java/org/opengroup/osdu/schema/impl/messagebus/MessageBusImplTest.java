/*
  Copyright 2021 Google LLC
  Copyright 2021 EPAM Systems, Inc

  Licensed under the Apache License, Version 2.0 (the "License");
  you may not use this file except in compliance with the License.
  You may obtain a copy of the License at

    http://www.apache.org/licenses/LICENSE-2.0

  Unless required by applicable law or agreed to in writing, software
  distributed under the License is distributed on an "AS IS" BASIS,
  WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
  See the License for the specific language governing permissions and
  limitations under the License.
 */

package org.opengroup.osdu.schema.impl.messagebus;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.MockitoJUnitRunner;
import org.opengroup.osdu.core.common.logging.JaxRsDpsLog;
import org.opengroup.osdu.core.common.model.http.DpsHeaders;
import org.opengroup.osdu.core.common.model.tenant.TenantInfo;
import org.opengroup.osdu.core.common.provider.interfaces.ITenantFactory;
import org.opengroup.osdu.oqm.core.OqmDriver;
import org.opengroup.osdu.oqm.core.model.OqmDestination;
import org.opengroup.osdu.oqm.core.model.OqmMessage;
import org.opengroup.osdu.oqm.core.model.OqmTopic;
import org.opengroup.osdu.schema.configuration.EventMessagingPropertiesConfig;
import org.opengroup.osdu.schema.destination.provider.impl.OqmDestinationProvider;
import org.opengroup.osdu.schema.logging.AuditLogger;

@RunWith(MockitoJUnitRunner.class)
public class MessageBusImplTest {

  private static final String SCHEMA_ID = "schemaId";
  private static final String EVENT_TYPE = "eventType";
  private static final String TENANT_NAME = "tenantName";
  private static final String DATA_PARTITION_ID = "partitionId";
  private static final String CORRELATION_ID = "correlationId";
  private static final String AUTH_TOKEN = "Bearer secret-token";

  @Mock
  private OqmTopic oqmTopic;

  @Mock
  private OqmDriver driver;

  @Mock
  private TenantInfo tenantInfo;

  @Mock
  private ITenantFactory tenantFactory;

  @Mock
  private DpsHeaders headers;

  @Mock
  private OqmDestinationProvider destinationProvider;

  @Mock
  private EventMessagingPropertiesConfig eventMessagingPropertiesConfig;

  @Mock
  private JaxRsDpsLog logger;

  @Mock
  private AuditLogger auditLogger;

  @InjectMocks
  private MessageBusImpl sut;

  @Test
  public void shouldNot_publishEventMessage_WhenFlagIsFalse() {
    when(this.eventMessagingPropertiesConfig.isMessagingEnabled()).thenReturn(false);

    this.sut.publishMessage(SCHEMA_ID, EVENT_TYPE);

    verify(this.driver, never()).publish(any(OqmMessage.class), any(), any());
  }

  @Test
  public void should_publishEventMessage_WhenFlagIsTrue_andNotMutateHeaders() {
    when(this.eventMessagingPropertiesConfig.isMessagingEnabled()).thenReturn(true);
    when(this.tenantInfo.getName()).thenReturn(TENANT_NAME);
    Map<String, String> headersMap = new HashMap<>();
    headersMap.put(DpsHeaders.DATA_PARTITION_ID, DATA_PARTITION_ID);
    headersMap.put(DpsHeaders.CORRELATION_ID, CORRELATION_ID);
    headersMap.put(DpsHeaders.AUTHORIZATION, AUTH_TOKEN);
    when(this.headers.getHeaders()).thenReturn(headersMap);

    this.sut.publishMessage(SCHEMA_ID, EVENT_TYPE);

    ArgumentCaptor<OqmMessage> messageCaptor = ArgumentCaptor.forClass(OqmMessage.class);
    verify(this.driver, times(1)).publish(messageCaptor.capture(), any(), any());

    Map<String, String> publishedAttributes = messageCaptor.getValue().getAttributes();
    assertEquals(DATA_PARTITION_ID, publishedAttributes.get(DpsHeaders.DATA_PARTITION_ID));
    assertEquals(TENANT_NAME, publishedAttributes.get(DpsHeaders.ACCOUNT_ID));
    assertEquals(CORRELATION_ID, publishedAttributes.get(DpsHeaders.CORRELATION_ID));
    assertFalse(publishedAttributes.containsKey(DpsHeaders.AUTHORIZATION));

    // Request-scoped headers map must not be mutated
    assertEquals(AUTH_TOKEN, headersMap.get(DpsHeaders.AUTHORIZATION));
    assertFalse(headersMap.containsKey(DpsHeaders.ACCOUNT_ID));
  }

  @Test
  public void shouldNot_publishSystemSchemaEvent_WhenFlagIsFalse() {
    when(eventMessagingPropertiesConfig.isMessagingEnabled()).thenReturn(false);

    sut.publishMessageForSystemSchema(SCHEMA_ID, EVENT_TYPE);

    verify(tenantFactory, never()).listTenantInfo();
    verify(driver, never()).publish(any(OqmMessage.class), any(), any());
    verify(auditLogger, never()).systemSchemaNotificationSuccess(any());
    verify(auditLogger, never()).systemSchemaNotificationFailure(any());
  }

  @Test
  public void should_fanOutSystemSchemaEvent_ToAllTenants_andNotMutateHeaders() {
    when(eventMessagingPropertiesConfig.isMessagingEnabled()).thenReturn(true);

    TenantInfo tenant1 = buildTenant("tenant-a", "partition-a");
    TenantInfo tenant2 = buildTenant("tenant-b", "partition-b");
    OqmDestination dest1 = OqmDestination.builder().partitionId("partition-a").build();
    OqmDestination dest2 = OqmDestination.builder().partitionId("partition-b").build();

    when(tenantFactory.listTenantInfo()).thenReturn(Arrays.asList(tenant1, tenant2));
    when(destinationProvider.getDestination(tenant1, "")).thenReturn(dest1);
    when(destinationProvider.getDestination(tenant2, "")).thenReturn(dest2);

    Map<String, String> headersMap = new HashMap<>();
    headersMap.put(DpsHeaders.DATA_PARTITION_ID, "system");
    headersMap.put(DpsHeaders.CORRELATION_ID, CORRELATION_ID);
    headersMap.put(DpsHeaders.AUTHORIZATION, AUTH_TOKEN);
    when(headers.getHeaders()).thenReturn(headersMap);

    sut.publishMessageForSystemSchema(SCHEMA_ID, EVENT_TYPE);

    ArgumentCaptor<OqmMessage> messageCaptor = ArgumentCaptor.forClass(OqmMessage.class);
    ArgumentCaptor<OqmDestination> destCaptor = ArgumentCaptor.forClass(OqmDestination.class);
    verify(driver, times(2)).publish(messageCaptor.capture(), any(), destCaptor.capture());

    List<OqmMessage> messages = messageCaptor.getAllValues();
    List<OqmDestination> destinations = destCaptor.getAllValues();

    assertEquals(dest1, destinations.get(0));
    assertEquals("partition-a", messages.get(0).getAttributes().get(DpsHeaders.DATA_PARTITION_ID));
    assertEquals("tenant-a", messages.get(0).getAttributes().get(DpsHeaders.ACCOUNT_ID));
    assertEquals(CORRELATION_ID, messages.get(0).getAttributes().get(DpsHeaders.CORRELATION_ID));
    assertFalse(messages.get(0).getAttributes().containsKey(DpsHeaders.AUTHORIZATION));

    assertEquals(dest2, destinations.get(1));
    assertEquals("partition-b", messages.get(1).getAttributes().get(DpsHeaders.DATA_PARTITION_ID));
    assertEquals("tenant-b", messages.get(1).getAttributes().get(DpsHeaders.ACCOUNT_ID));
    assertEquals(CORRELATION_ID, messages.get(1).getAttributes().get(DpsHeaders.CORRELATION_ID));
    assertFalse(messages.get(1).getAttributes().containsKey(DpsHeaders.AUTHORIZATION));

    verify(headers, times(1)).addCorrelationIdIfMissing();
    verify(auditLogger, times(1)).systemSchemaNotificationSuccess(Collections.singletonList(SCHEMA_ID));
    verify(auditLogger, never()).systemSchemaNotificationFailure(any());

    // Request-scoped headers map must not be mutated
    assertEquals("system", headersMap.get(DpsHeaders.DATA_PARTITION_ID));
    assertEquals(AUTH_TOKEN, headersMap.get(DpsHeaders.AUTHORIZATION));
    assertFalse(headersMap.containsKey(DpsHeaders.ACCOUNT_ID));
  }

  @Test
  public void should_skipPublishSystemSchemaEvent_WhenTenantListIsEmpty() {
    when(eventMessagingPropertiesConfig.isMessagingEnabled()).thenReturn(true);
    when(tenantFactory.listTenantInfo()).thenReturn(Collections.emptyList());

    sut.publishMessageForSystemSchema(SCHEMA_ID, EVENT_TYPE);

    verify(driver, never()).publish(any(OqmMessage.class), any(), any());
    verify(auditLogger, never()).systemSchemaNotificationSuccess(any());
    verify(auditLogger, never()).systemSchemaNotificationFailure(any());
  }

  @Test
  public void should_continuePublishingRemainingTenants_WhenOneTenantFails() {
    when(eventMessagingPropertiesConfig.isMessagingEnabled()).thenReturn(true);

    TenantInfo tenant1 = buildTenant("tenant-a", "partition-a");
    TenantInfo tenant2 = buildTenant("tenant-b", "partition-b");
    OqmDestination dest1 = OqmDestination.builder().partitionId("partition-a").build();
    OqmDestination dest2 = OqmDestination.builder().partitionId("partition-b").build();

    when(tenantFactory.listTenantInfo()).thenReturn(Arrays.asList(tenant1, tenant2));
    when(destinationProvider.getDestination(tenant1, "")).thenReturn(dest1);
    when(destinationProvider.getDestination(tenant2, "")).thenReturn(dest2);

    Map<String, String> headersMap = new HashMap<>();
    headersMap.put(DpsHeaders.CORRELATION_ID, CORRELATION_ID);
    when(headers.getHeaders()).thenReturn(headersMap);

    doThrow(new RuntimeException("broker error"))
        .when(driver).publish(any(OqmMessage.class), any(), eq(dest1));

    sut.publishMessageForSystemSchema(SCHEMA_ID, EVENT_TYPE);

    verify(driver, times(1)).publish(any(OqmMessage.class), any(), eq(dest1));
    verify(driver, times(1)).publish(any(OqmMessage.class), any(), eq(dest2));
    verify(auditLogger, times(1)).systemSchemaNotificationFailure(
        Collections.singletonList(SCHEMA_ID + " (failed partitions: partition-a)"));
    verify(auditLogger, never()).systemSchemaNotificationSuccess(any());
  }

  @Test
  public void should_continuePublishingRemainingTenants_WhenTenantEntryIsNull() {
    when(eventMessagingPropertiesConfig.isMessagingEnabled()).thenReturn(true);

    TenantInfo tenant2 = buildTenant("tenant-b", "partition-b");
    OqmDestination dest2 = OqmDestination.builder().partitionId("partition-b").build();

    when(tenantFactory.listTenantInfo()).thenReturn(Arrays.asList(null, tenant2));
    when(destinationProvider.getDestination(tenant2, "")).thenReturn(dest2);
    when(headers.getHeaders()).thenReturn(new HashMap<>());

    sut.publishMessageForSystemSchema(SCHEMA_ID, EVENT_TYPE);

    verify(driver, times(1)).publish(any(OqmMessage.class), any(), eq(dest2));
    verify(auditLogger, times(1)).systemSchemaNotificationFailure(
        Collections.singletonList(SCHEMA_ID + " (failed partitions: unknown)"));
    verify(auditLogger, never()).systemSchemaNotificationSuccess(any());
  }

  private TenantInfo buildTenant(String name, String dataPartitionId) {
    TenantInfo info = new TenantInfo();
    info.setName(name);
    info.setDataPartitionId(dataPartitionId);
    return info;
  }
}
