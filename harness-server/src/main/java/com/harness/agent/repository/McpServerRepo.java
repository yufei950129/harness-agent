package com.harness.agent.repository;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import com.harness.agent.entity.McpServerEntity;

/** MCP 服务器实体的 JPA 仓储。 */
public interface McpServerRepo extends JpaRepository<McpServerEntity, Long> {

	/** 按 id 升序查询全部 MCP 服务器。 */
    List<McpServerEntity> findAllByOrderByIdAsc();
}

