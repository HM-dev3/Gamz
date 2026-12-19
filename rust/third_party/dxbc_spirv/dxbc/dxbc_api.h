#pragma once

#include <optional>

#include "dxbc_converter.h"

#include "../ir/ir_legalize.h"

namespace dxbc_spv::dxbc {

                                                                
                                
std::optional<ir::Builder> compileShaderToIr(const void* data, size_t size,
  const Converter::Options& convertOptions);

                                                               
                                                       
std::optional<ir::Builder> compileShaderToLegalizedIr(const void* data, size_t size,
  const Converter::Options& convertOptions, const ir::CompileOptions& compileOptions);

}
