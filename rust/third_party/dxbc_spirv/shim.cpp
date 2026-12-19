#include <cstddef>
#include <cstdint>
#include <cstdlib>
#include <cstring>
#include <unordered_map>
#include <utility>
#include <vector>

#include <dxbc/dxbc_container.h>
#include <dxbc/dxbc_converter.h>
#include <ir/ir.h>
#include <ir/ir_builder.h>
#include <ir/ir_legalize.h>
#include <ir/passes/ir_pass_lower_io.h>
#include <spirv/spirv_builder.h>
#include <spirv/spirv_mapping.h>
#include <util/util_byte_stream.h>

namespace {

bool rewriteLocalSizeId(std::vector<uint32_t>& words) {
  if (words.size() < 5)
    return false;
  std::unordered_map<uint32_t, uint32_t> constants;
  for (size_t pc = 5u; pc < words.size();) {
    const uint32_t wordCount = words[pc] >> 16u;
    const uint32_t opcode = words[pc] & 0xffffu;
    if (wordCount == 0u || pc + wordCount > words.size())
      return false;
    if (opcode == 43u && wordCount == 4u)
      constants[words[pc + 2u]] = words[pc + 3u];
    pc += wordCount;
  }
  for (size_t pc = 5u; pc < words.size();) {
    const uint32_t wordCount = words[pc] >> 16u;
    const uint32_t opcode = words[pc] & 0xffffu;
    if (wordCount == 0u || pc + wordCount > words.size())
      return false;
    if (opcode == 331u && wordCount == 6u && words[pc + 2u] == 38u) {
      auto x = constants.find(words[pc + 3u]);
      auto y = constants.find(words[pc + 4u]);
      auto z = constants.find(words[pc + 5u]);
      if (x == constants.end() || y == constants.end() || z == constants.end())
        return false;
      words[pc] = (6u << 16u) | 16u;
      words[pc + 2u] = 17u;
      words[pc + 3u] = x->second;
      words[pc + 4u] = y->second;
      words[pc + 5u] = z->second;
    }
    pc += wordCount;
  }
  return true;
}

bool isSpirvValid(const std::vector<uint32_t>& words) {
  if (words.size() < 5u || words[0] != 0x07230203u)
    return false;
  size_t pc = 5u;
  while (pc < words.size()) {
    const uint32_t wordCount = words[pc] >> 16u;
    if (wordCount == 0u || pc + wordCount > words.size())
      return false;
    pc += wordCount;
  }
  return true;
}

}

extern "C" int gamez_dxbc_to_spirv(const uint8_t* data, size_t size, int enableFp16, uint8_t** outData, size_t* outSize) {
  if (!data || !outData || !outSize)
    return -1;
  *outData = nullptr;
  *outSize = 0;
  dxbc_spv::util::ByteReader reader(data, size);
  dxbc_spv::dxbc::Container container(reader);
  if (!container)
    return -2;
  dxbc_spv::dxbc::Converter::Options dxbcOptions = {};
  dxbcOptions.includeDebugNames = false;
  dxbcOptions.name = "lsfg";
  dxbc_spv::dxbc::Converter converter(std::move(container), dxbcOptions);
  dxbc_spv::ir::Builder builder;
  if (!converter.convertShader(builder))
    return -3;
  dxbc_spv::ir::CompileOptions compileOptions = {};
  compileOptions.bufferOptions.useTypedForSparseFeedback = true;
  compileOptions.bufferIndexing.allowDynamicIndexing = true;
  compileOptions.cseOptions.relocateDescriptorLoad = true;
  compileOptions.cseOptions.resolveOverlappingLoads = true;
  compileOptions.descriptorIndexing.optimizeDescriptorIndexing = true;
  compileOptions.min16Options.enableFloat16 = enableFp16 != 0;
  compileOptions.min16Options.enableInt16 = enableFp16 != 0;
  dxbc_spv::ir::legalizeIr(builder, compileOptions);
  {
    dxbc_spv::ir::LowerIoPass pass(builder);
    pass.lowerSampleCountToSpecConstant(0u);
    uint32_t cbv = 0u;
    pass.lowerLegacyBuiltInToCbv(dxbc_spv::ir::BuiltIn::eLegacyConstFloat, 0u, cbv++);
    pass.lowerLegacyBuiltInToCbv(dxbc_spv::ir::BuiltIn::eLegacyConstInt, 0u, cbv++);
    pass.lowerLegacyBuiltInToCbv(dxbc_spv::ir::BuiltIn::eLegacyConstBool, 0u, cbv++);
    pass.lowerLegacyBuiltInToCbv(dxbc_spv::ir::BuiltIn::eLegacyAlphaTest, 0u, cbv++);
    pass.lowerLegacyBuiltInToCbv(dxbc_spv::ir::BuiltIn::eLegacyFog, 0u, cbv++);
    pass.lowerLegacyBuiltInToCbv(dxbc_spv::ir::BuiltIn::eLegacyClipPlanes, 0u, cbv++);
    pass.lowerLegacyBuiltInToCbv(dxbc_spv::ir::BuiltIn::eLegacyPointArgs, 0u, cbv++);
    pass.lowerLegacyBuiltInToCbv(dxbc_spv::ir::BuiltIn::eLegacySamplerState, 0u, cbv++);
    pass.lowerLegacyBuiltInToCbv(dxbc_spv::ir::BuiltIn::eLegacyTextureStage, 0u, cbv++);
  }
  dxbc_spv::spirv::BasicResourceMapping mapping = {};
  dxbc_spv::spirv::SpirvBuilder::Options spirvOptions = {};
  spirvOptions.includeDebugNames = false;
  spirvOptions.floatControls2 = false;
  spirvOptions.supportedRoundModesF16 = spirvOptions.supportedRoundModesF32 = spirvOptions.supportedRoundModesF64 =
    dxbc_spv::ir::RoundMode::eNearestEven | dxbc_spv::ir::RoundMode::eZero;
  spirvOptions.supportedDenormModesF16 = dxbc_spv::ir::DenormMode::eFlush;
  spirvOptions.supportedDenormModesF32 = spirvOptions.supportedDenormModesF64 =
    dxbc_spv::ir::DenormMode::eFlush | dxbc_spv::ir::DenormMode::ePreserve;
  dxbc_spv::spirv::SpirvBuilder spirvBuilder(builder, mapping, spirvOptions);
  spirvBuilder.buildSpirvBinary();
  std::vector<uint32_t> words = spirvBuilder.getSpirvBinary();
  if (!rewriteLocalSizeId(words) || !isSpirvValid(words))
    return -4;
  const size_t bytes = words.size() * sizeof(uint32_t);
  uint8_t* buffer = static_cast<uint8_t*>(std::malloc(bytes));
  if (!buffer)
    return -5;
  std::memcpy(buffer, words.data(), bytes);
  *outData = buffer;
  *outSize = bytes;
  return 0;
}

extern "C" void gamez_dxbc_free(uint8_t* data) {
  std::free(data);
}
