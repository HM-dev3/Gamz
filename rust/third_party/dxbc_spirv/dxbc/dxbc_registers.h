#pragma once

#include "dxbc_parser.h"
#include "dxbc_types.h"

#include "../ir/ir_builder.h"

#include "../util/util_small_vector.h"

namespace dxbc_spv::dxbc {

class Converter;

                            
  
                                                      
                                              
class RegisterFile {
  constexpr static uint32_t MaxTgsmSize = 32768u;
  constexpr static uint32_t ThisCbSize = 256u;
public:

  explicit RegisterFile(Converter& converter);

  ~RegisterFile();

                                                                
                                                         
  void handleHsPhase();

                                  
  bool handleDclIndexableTemp(ir::Builder& builder, const Instruction& op);

                                
  bool handleDclTgsmRaw(ir::Builder& builder, const Instruction& op);
  bool handleDclTgsmStructured(ir::Builder& builder, const Instruction& op);

                                                         
  bool handleDclFunctionBody(
          ir::Builder&            builder,
    const Instruction&            op);

                                                                            
  bool handleDclFunctionTable(
          ir::Builder&            builder,
    const Instruction&            op);

                                                                      
  bool handleDclInterface(
          ir::Builder&            builder,
    const Instruction&            op);

                                                                       
                                                                     
                                                     
  ir::SsaDef getFunctionForLabel(
          ir::Builder&            builder,
    const Instruction&            op,
    const Operand&                operand);

                                  
  ir::SsaDef emitLoad(
          ir::Builder&            builder,
    const Instruction&            op,
    const Operand&                operand,
          WriteMask               componentMask,
          ir::ScalarType          type);

                                   
  bool emitStore(
          ir::Builder&            builder,
    const Instruction&            op,
    const Operand&                operand,
          ir::SsaDef              value);

                                        
  ir::SsaDef emitTgsmLoad(
          ir::Builder&            builder,
    const Instruction&            op,
    const Operand&                operand,
          ir::SsaDef              elementIndex,
          ir::SsaDef              elementOffset,
          WriteMask               componentMask,
          ir::ScalarType          scalarType);

                                       
  bool emitTgsmStore(
          ir::Builder&            builder,
    const Instruction&            op,
    const Operand&                operand,
          ir::SsaDef              elementIndex,
          ir::SsaDef              elementOffset,
          ir::SsaDef              data);

                                                   
  std::pair<ir::SsaDef, ir::SsaDef> computeTgsmAddress(
          ir::Builder&            builder,
    const Instruction&            op,
    const Operand&                operand,
    const Operand&                address);

                             
  bool emitFcall(
          ir::Builder&            builder,
    const Instruction&            op);

                                                
  ir::SsaDef emitThisLoad(
          ir::Builder&            builder,
    const Instruction&            op,
    const Operand&                operand,
          WriteMask               componentMask,
          ir::ScalarType          scalarType);

private:

  Converter& m_converter;

  using FunctionTable = util::small_vector<ir::SsaDef, 16u>;

  struct Interface {
    uint32_t index = 0u;
    uint32_t count = 0u;
    util::small_vector<ir::SsaDef, 16u> functions;
  };

  util::small_vector<ir::SsaDef, 256u> m_rRegs;
  util::small_vector<ir::SsaDef,  16u> m_xRegs;
  util::small_vector<ir::SsaDef,  16u> m_gRegs;
  util::small_vector<ir::SsaDef,  16u> m_labels;
  util::small_vector<ir::SsaDef,  16u> m_functionBodies;

  util::small_vector<FunctionTable, 16u> m_functionTables;
  util::small_vector<Interface, 16u> m_interfaces;

  ir::SsaDef m_thisCb;
  ir::SsaDef m_thisFunction;

  ir::SsaDef loadArrayIndex(ir::Builder& builder, const Instruction& op, const Operand& operand);

  ir::SsaDef getOrDeclareTemp(ir::Builder& builder, uint32_t index, Component component);

  ir::SsaDef getIndexableTemp(uint32_t index);

  ir::SsaDef getTgsmRegister(const Instruction& op, const Operand& operand);

  bool declareLds(ir::Builder& builder, const Instruction& op, const Operand& operand, const ir::Type& type);

  ir::SsaDef declareEmptyFunction(ir::Builder& builder, const Operand& operand);

  ir::SsaDef loadThisCb(ir::Builder& builder);

  ir::SsaDef buildFcallFunction(ir::Builder& builder, const Instruction& op, uint32_t fpIndex, uint32_t fpCount, uint32_t function);

  ir::SsaDef buildThisFunction(ir::Builder& builder);

};

}
