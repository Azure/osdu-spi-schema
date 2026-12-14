package org.opengroup.osdu.schema.destination.provider.impl;

import static org.junit.Assert.assertEquals;
import static org.mockito.Mockito.when;

import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.mockito.Mock;
import org.mockito.junit.MockitoJUnitRunner;
import org.opengroup.osdu.core.common.model.tenant.TenantInfo;
import org.opengroup.osdu.core.common.provider.interfaces.ITenantFactory;

@RunWith(MockitoJUnitRunner.Silent.class)
public class DestinationProviderConcreteTest {

  private static final String PARTITION_ID = "partition";
  private static final String TENANT_NAME = "tenant";

  @Mock
  private ITenantFactory tenantFactory;
  @Mock
  private TenantInfo tenantInfo;

  @Before
  public void setUp() {
    when(tenantFactory.getTenantInfo(PARTITION_ID)).thenReturn(tenantInfo);
    when(tenantInfo.getDataPartitionId()).thenReturn(PARTITION_ID);
    when(tenantInfo.getName()).thenReturn(TENANT_NAME);
  }

  @Test
  public void obmDestinationProvider_buildsDestinationForPartition() {
    ObmDestinationProvider provider = new ObmDestinationProvider(tenantFactory);

    assertEquals(PARTITION_ID, provider.getDestination(PARTITION_ID).getPartitionId());
  }

  @Test
  public void osmDestinationProvider_buildsDestinationForPartition() {
    OsmDestinationProvider provider = new OsmDestinationProvider(tenantFactory);

    assertEquals(PARTITION_ID, provider.getDestination(PARTITION_ID).getPartitionId());
  }

  @Test
  public void oqmDestinationProvider_buildsDestinationForPartition() {
    OqmDestinationProvider provider = new OqmDestinationProvider(tenantFactory);

    assertEquals(PARTITION_ID, provider.getDestination(PARTITION_ID).getPartitionId());
  }
}
