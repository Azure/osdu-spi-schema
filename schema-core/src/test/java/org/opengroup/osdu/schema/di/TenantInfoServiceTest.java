package org.opengroup.osdu.schema.di;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.mockito.Mockito.when;

import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.opengroup.osdu.core.common.model.http.DpsHeaders;
import org.opengroup.osdu.core.common.model.tenant.TenantInfo;
import org.opengroup.osdu.core.common.provider.interfaces.ITenantFactory;

@ExtendWith(MockitoExtension.class)
class TenantInfoServiceTest {

  private static final String PARTITION_ID = "opendes";

  @Mock
  private ITenantFactory tenantFactory;

  @Mock
  private DpsHeaders headers;

  private TenantInfoService tenantInfoService;

  @BeforeEach
  void setUp() {
    tenantInfoService = new TenantInfoService(tenantFactory, headers);
  }

  @Test
  void getTenantInfo_resolvesTenantFromCurrentPartition() {
    TenantInfo tenantInfo = new TenantInfo();
    when(headers.getPartitionId()).thenReturn(PARTITION_ID);
    when(tenantFactory.getTenantInfo(PARTITION_ID)).thenReturn(tenantInfo);

    assertSame(tenantInfo, tenantInfoService.getTenantInfo());
  }

  @Test
  void getAllTenantInfos_returnsCopyOfAllTenants() {
    TenantInfo first = new TenantInfo();
    TenantInfo second = new TenantInfo();
    when(tenantFactory.listTenantInfo()).thenReturn(List.of(first, second));

    List<TenantInfo> tenants = tenantInfoService.getAllTenantInfos();

    assertEquals(List.of(first, second), tenants);
  }
}
