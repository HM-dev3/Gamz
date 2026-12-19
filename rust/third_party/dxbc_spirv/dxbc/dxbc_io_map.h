#pragma once

#include "dxbc_container.h"
#include "dxbc_parser.h"
#include "dxbc_signature.h"
#include "dxbc_types.h"

#include "../ir/ir_builder.h"

#include "../util/util_small_vector.h"

namespace dxbc_spv::dxbc {

class Converter;

                                                                    
                                                                 
                                                                      
struct IoVarInfo {
                                                                     
                                                             
  RegisterType regType = RegisterType::eNull;

                                                                 
                                                                     
  uint32_t regIndex = 0u;
  uint32_t regCount = 0u;

                                                                  
                                            
  int32_t gsStream = -1;

                                                                        
                                                                      
                               
  Sysval sv = Sysval::eNone;

                                                     
  WriteMask componentMask = { };

                                                                       
                                                               
  ir::Type baseType = { };

                                                                       
                                                                       
                                                                       
  ir::SsaDef baseDef = { };

                                                                      
                                                                       
  int32_t baseIndex = -1;

                                                                      
                                                                       
                                                                            
  ir::SsaDef evalCentroid = { };
  ir::SsaDef evalSample = { };
  ir::SsaDef evalSnapped = { };

                                                                
  bool matches(RegisterType type, uint32_t index, int32_t stream, WriteMask mask) const {
    return type == regType && (mask & componentMask) && stream == gsStream &&
      (index >= regIndex && index < regIndex + regCount);
  }
};


                                    
struct IoRegisterIndex {
  RegisterType regType = RegisterType::eNull;
  ir::SsaDef vertexIndex = { };
  ir::SsaDef regIndexRelative = { };
  uint32_t regIndexAbsolute = 0u;
};


                     
  
                                                                
                                                                 
                        
class IoMap {
  constexpr static uint32_t MaxIoArraySize = 32u;

  using IoVarList = util::small_vector<IoVarInfo, 32u>;
public:

  explicit IoMap(Converter& converter);

  ~IoMap();

                                                                          
                                                                 
  bool init(const Container& dxbc, ShaderType shaderType);

                                                                          
                                                                        
  bool handleDclStream(const Operand& operand);

                                                                            
  void handleHsPhase();

                                                                                
                                                                           
  bool handleDclIoVar(ir::Builder& builder, const Instruction& op);

                                                              
  bool handleDclIndexRange(ir::Builder& builder, const Instruction& op);

                                                                          
  bool handleEmitVertex(ir::Builder& builder, uint32_t stream);

                                                                             
                                                                           
                           
  bool handleEval(
          ir::Builder&            builder,
    const Instruction&            op);

                                                                              
                                                                             
                                                     
    
                                                                                  
                                                                              
                                                     
    
                                        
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

                                                   
    
                                                                                
                                                                                 
                                                               
  bool emitHsControlPointPhasePassthrough(ir::Builder& builder);

                                                            
                                          
  bool emitGsPassthrough(ir::Builder& builder);

                                                                                
                                                                                  
  bool applyMaxTessFactor(ir::Builder& builder);

private:

  Converter&      m_converter;
  ShaderType      m_shaderType = { };

  Signature       m_isgn = { };
  Signature       m_osgn = { };
  Signature       m_psgn = { };

  uint32_t        m_gsConvertedCount = 0u;

  ir::SsaDef      m_clipDistanceIn = { };
  ir::SsaDef      m_clipDistanceOut = { };

  ir::SsaDef      m_cullDistanceIn = { };
  ir::SsaDef      m_cullDistanceOut = { };

  ir::SsaDef      m_tessFactorInner = { };
  ir::SsaDef      m_tessFactorOuter = { };

  ir::SsaDef      m_vertexCountIn = { };

  ir::SsaDef      m_convertEvalOffsetFunction = { };

  IoVarList       m_variables;
  IoVarList       m_indexRanges;


                                                               
                                                  
  ir::SsaDef determineActualVertexCount(ir::Builder& builder);
  ir::SsaDef determineIncomingVertexCount(ir::Builder& builder, uint32_t arraySize);

  bool declareIoBuiltIn(ir::Builder& builder, RegisterType regType);

  bool declareIoRegisters(ir::Builder& builder, const Instruction& op, RegisterType regType);


                                                              
                                                          
  bool declareIoSignatureVars(
          ir::Builder&            builder,
    const Signature*              signature,
          RegisterType            regType,
          uint32_t                regIndex,
          uint32_t                arraySize,
          WriteMask               componentMask,
          ir::InterpolationModes  interpolation);


                                                              
                                     
  bool declareIoSysval(
          ir::Builder&            builder,
    const Signature*              signature,
          RegisterType            regType,
          uint32_t                regIndex,
          uint32_t                arraySize,
          WriteMask               componentMask,
          Sysval                  sv,
          ir::InterpolationModes  interpolation);


                                                                   
  bool declareSimpleBuiltIn(
          ir::Builder&            builder,
    const SignatureEntry*         signatureEntry,
          RegisterType            regType,
          uint32_t                regIndex,
          WriteMask               componentMask,
          Sysval                  sv,
    const ir::Type&               type,
          ir::BuiltIn             builtIn,
          ir::InterpolationModes  interpolation);


                                                                  
                                                                       
  bool declareDedicatedBuiltIn(
          ir::Builder&            builder,
          RegisterType            regType,
    const ir::BasicType&          type,
          ir::BuiltIn             builtIn,
    const char*                   semanticName);


                                                          
                                                     
  bool declareClipCullDistance(
          ir::Builder&            builder,
    const Signature*              signature,
          RegisterType            regType,
          uint32_t                regIndex,
          uint32_t                arraySize,
          WriteMask               componentMask,
          Sysval                  sv,
          ir::InterpolationModes  interpolation);


                                                              
                                                               
  bool declareTessFactor(
          ir::Builder&            builder,
    const SignatureEntry*         signatureEntry,
          RegisterType            regType,
          uint32_t                regIndex,
          WriteMask               componentMask,
          Sysval                  sv);


                                                                
                                          
  ir::SsaDef loadTessControlPointId(ir::Builder& builder);


                                                                  
                                                               
  ir::SsaDef loadIoRegister(
          ir::Builder&            builder,
          ir::ScalarType          scalarType,
          RegisterType            regType,
          ir::SsaDef              vertexIndex,
          ir::SsaDef              regIndexRelative,
          uint32_t                regIndexAbsolute,
          Swizzle                 swizzle,
          WriteMask               writeMask);


                                                                
                                                                
                     
  bool storeIoRegister(
          ir::Builder&            builder,
          RegisterType            regType,
          ir::SsaDef              vertexIndex,
          ir::SsaDef              regIndexRelative,
          uint32_t                regIndexAbsolute,
          int32_t                 stream,
          WriteMask               writeMask,
          ir::SsaDef              value);


                                                              
                                               
  ir::SsaDef interpolateIoRegister(
          ir::Builder&            builder,
          ir::OpCode              opCode,
          ir::ScalarType          scalarType,
          RegisterType            regType,
          ir::SsaDef              regIndexRelative,
          uint32_t                regIndexAbsolute,
          Swizzle                 swizzle,
          WriteMask               writeMask,
          ir::SsaDef              argument);


                                                                  
                                                          
  ir::SsaDef computeRegisterAddress(
          ir::Builder&            builder,
    const IoVarInfo&              var,
          ir::SsaDef              vertexIndex,
          ir::SsaDef              regIndexRelative,
          uint32_t                regIndexAbsolute,
          WriteMask               component);



                                                           
  std::pair<ir::Type, ir::SsaDef> emitDynamicLoadFunction(
          ir::Builder&            builder,
    const IoVarInfo&              var,
          uint32_t                arraySize);


                                                             
  std::pair<ir::Type, ir::SsaDef> emitDynamicStoreFunction(
          ir::Builder&            builder,
    const IoVarInfo&              var,
          uint32_t                arraySize);


                                                      
  ir::SsaDef emitConvertEvalOffsetFunction(
          ir::Builder&            builder);


                                                                      
  ir::SsaDef emitInterpolationFunction(
          ir::Builder&            builder,
    const IoVarInfo&              var,
          ir::OpCode              opCode);


                                                                  
                               
  ir::SsaDef getInterpolationFunction(
          ir::Builder&            builder,
          IoVarInfo&              var,
          ir::OpCode              opCode);


                                                                         
                                                                               
  ir::SsaDef getCurrentFunction() const;


                                                              
  ir::ScalarType getIndexedBaseType(
    const IoVarInfo&              var);


                                                                     
                                                            
  IoRegisterIndex loadRegisterIndices(
          ir::Builder&            builder,
    const Instruction&            op,
    const Operand&                operand);


                                                                      
                            
  ir::SsaDef convertScalar(ir::Builder& builder, ir::ScalarType dstType, ir::SsaDef value);


                                                         
  IoVarInfo* findIoVar(IoVarList& list, RegisterType regType, uint32_t regIndex, int32_t stream, WriteMask mask);


                                                                   
                                                 
  bool handleGsOutputStreams(ir::Builder& builder);


  void emitSemanticName(ir::Builder& builder, ir::SsaDef def, const SignatureEntry& entry) const;

  void emitDebugName(ir::Builder& builder, ir::SsaDef def, RegisterType type, uint32_t index, WriteMask mask, const SignatureEntry* sigEntry) const;

  Sysval determineSysval(const Instruction& op) const;

  ir::InterpolationModes determineInterpolationMode(const Instruction& op) const;

  RegisterType normalizeRegisterType(RegisterType regType) const;

  bool sysvalNeedsMirror(RegisterType regType, Sysval sv) const;

  bool sysvalNeedsBuiltIn(RegisterType regType, Sysval sv) const;

  ir::Op& addDeclarationArgs(ir::Op& declaration, RegisterType type, ir::InterpolationModes interpolation) const;

  bool isInputRegister(RegisterType type) const;

  const Signature* selectSignature(RegisterType type) const;

  bool initSignature(Signature& sig, util::ByteReader reader);

  int32_t getCurrentGsStream() const;

  static bool isRegularIoRegister(RegisterType type);

  static bool isInvariant(ir::BuiltIn builtIn);

};

}
