#pragma once

#include <array>
#include <cstddef>
#include <cstdint>
#include <iterator>
#include <unordered_set>
#include <utility>
#include <vector>

#include "ir.h"
#include "ir_container.h"

#include "../util/util_small_vector.h"

namespace dxbc_spv::ir {

using util::small_vector;

                                        
struct OpList {
  SsaDef head = { };
  SsaDef tail = { };
};


                                                             
                                                                  
struct OpMetadata {
  using UseList = small_vector<SsaDef, 4>;

  SsaDef prev = { };
  SsaDef next = { };

  Op op = { };

  UseList uses = { };
};


                  
class Builder {

public:

  class iterator {

  public:

    using iterator_category = std::bidirectional_iterator_tag;
    using difference_type = std::ptrdiff_t;
    using value_type = Op;
    using reference_type = const Op&;
    using pointer = const Op*;

    iterator() = default;

    iterator(const Builder& builder, SsaDef def)
    : m_builder(&builder), m_def(def) { }

    reference_type operator * () const {
      return m_builder->getOp(m_def);
    }

    pointer operator -> () const {
      return &m_builder->getOp(m_def);
    }

    iterator& operator ++ () {
      m_def = m_builder->getNext(m_def);
      return *this;
    }

    iterator operator ++ (int) {
      iterator result = *this;
      m_def = m_builder->getNext(m_def);
      return result;
    }

    iterator& operator -- () {
      m_def = m_builder->getPrev(m_def);
      return *this;
    }

    iterator operator -- (int) {
      iterator result = *this;
      m_def = m_builder->getPrev(m_def);
      return result;
    }

    bool operator == (const iterator& other) const {
      return m_builder == other.m_builder && m_def == other.m_def;
    }

    bool operator != (const iterator& other) const {
      return !(this->operator == (other));
    }

  private:

    const Builder* m_builder = nullptr;
    SsaDef m_def = { };

  };


  class use_iterator {
    using list_iterator = typename OpMetadata::UseList::const_iterator;
  public:

    using iterator_category = std::bidirectional_iterator_tag;
    using difference_type = std::ptrdiff_t;
    using value_type = Op;
    using reference_type = const Op&;
    using pointer = const Op*;

    use_iterator() = default;

    use_iterator(const Builder& builder, list_iterator iter)
    : m_builder(&builder), m_iter(iter) { }

    reference_type operator * () const {
      return m_builder->getOp(*m_iter);
    }

    pointer operator -> () const {
      return &m_builder->getOp(*m_iter);
    }

    use_iterator& operator ++ () {
      m_iter++;
      return *this;
    }

    use_iterator operator ++ (int) {
      use_iterator result = *this;
      m_iter++;
      return result;
    }

    use_iterator& operator -- () {
      m_iter--;
      return *this;
    }

    use_iterator operator -- (int) {
      use_iterator result = *this;
      m_iter--;
      return result;
    }

    bool operator == (const use_iterator& other) const {
      return m_builder == other.m_builder && m_iter == other.m_iter;
    }

    bool operator != (const use_iterator& other) const {
      return !(this->operator == (other));
    }

  private:

    const Builder*  m_builder = nullptr;
    list_iterator   m_iter    = nullptr;

  };


  Builder();

  ~Builder();

                                                        
                                                   
  const Op& getOp(SsaDef def) const {
    return m_ops.at(def).op;
  }

                                                                             
                                                                  
  const Op& getOpForOperand(const Op& op, uint32_t operandIndex) const {
    dxbc_spv_assert(operandIndex < op.getFirstLiteralOperandIndex());
    return getOp(SsaDef(op.getOperand(operandIndex)));
  }

  const Op& getOpForOperand(SsaDef def, uint32_t operandIndex) const {
    return getOpForOperand(getOp(def), operandIndex);
  }

                                                                   
  SsaDef getNext(SsaDef def) const { return def ? m_ops.at(def).next : SsaDef(); }
  SsaDef getPrev(SsaDef def) const { return def ? m_ops.at(def).prev : SsaDef(); }

                                                    
  uint32_t getUseCount(SsaDef def) const {
    return uint32_t(m_ops.at(def).uses.size());
  }

                                                                   
                                                               
                                   
  [[nodiscard]] auto getUses(SsaDef def) const {
    auto& uses = m_ops.at(def).uses;

    return std::make_pair(
      use_iterator(*this, uses.begin()),
      use_iterator(*this, uses.end()));
  }

                                                                     
                                                                            
  template<typename Container>
  void getUses(SsaDef def, Container& container) {
    auto& uses = m_ops.at(def).uses;

    for (auto use : uses)
      container.push_back(use);
  }

                                                
  iterator begin() const {
    return iter(m_code.head);
  }

                                  
  iterator end() const {
    return iter(SsaDef());
  }

                                                
  iterator iter(SsaDef def) const {
    return iterator(*this, def);
  }

                                             
  std::pair<iterator, iterator> getInstructions() const {
    return { begin(), end() };
  }

                                                         
  std::pair<iterator, iterator> getDeclarations() const {
    return { begin(), iter(m_codeBlockStart) };
  }

                                                             
  std::pair<iterator, iterator> getCode() const {
    return { iter(m_codeBlockStart), end() };
  }

                                                                              
                                                                             
                                                     
  uint32_t getDefCount() const {
    return m_ops.getMaxValidDef().getId() + 1u;
  }

                                                                          
                               
  SsaDef getMaxValidDef() const {
    return m_ops.getMaxValidDef();
  }

                                                            
  template<typename... T>
  SsaDef makeConstant(T... args) {
    return add(Op::Constant(args...));
  }

                                
  SsaDef makeUndef(const Type& type) {
    return add(Op::Undef(type));
  }

                                                                       
  SsaDef makeConstantZero(const Type& t);

                                                            
                                         
  void setOpType(SsaDef def, const Type& type) {
    dxbc_spv_assert(def);
    m_ops.at(def).op.setType(type);
  }

                                                         
                                         
  void setOpFlags(SsaDef def, OpFlags flags) {
    dxbc_spv_assert(def);
    m_ops.at(def).op.setFlags(flags);
  }

                                                              
                                                             
                                                 
                                                             
  SsaDef add(Op op);

                                                            
                                                           
                                   
  SsaDef addBefore(SsaDef ref, Op op);

                                                           
                                                           
                                    
  SsaDef addAfter(SsaDef ref, Op op);

                                                            
                                                        
  SsaDef remove(SsaDef def);

                                                                
                                                        
  SsaDef removeOp(const Op& op);

                                                                  
                                                                   
                                                                     
                                         
  void rewriteOp(SsaDef def, Op op);

                                                                  
                                                                
                                                                     
  SsaDef rewriteDef(SsaDef oldDef, SsaDef newDef);

                                                                  
                                                                  
                                                                
                                          
  void reorderBefore(SsaDef ref, SsaDef first, SsaDef last);

                                                                    
  void reorderAfter(SsaDef ref, SsaDef first, SsaDef last);

                                                                   
                                                                 
                                                
  SsaDef setCursor(SsaDef def) {
    return std::exchange(m_cursor, def);
  }

                                                  
  void resetCursor();

  struct ConstantHash {
    size_t operator () (const Op& op) const;
  };

  struct ConstantEq {
    bool operator () (const Op& a, const Op& b) const;
  };

private:

  Container<OpMetadata> m_ops;

  std::unordered_set<Op, ConstantHash, ConstantEq> m_constants;

  OpList m_code;
  SsaDef m_codeBlockStart;
  SsaDef m_free = { };
  SsaDef m_cursor = { };

  std::pair<SsaDef, bool> writeOp(Op&& op);

  void addUse(SsaDef target, SsaDef user);

  void removeUse(SsaDef target, SsaDef user);

  void insertNode(SsaDef def);

  void insertNodes(SsaDef first, SsaDef last);

  SsaDef removeNode(SsaDef def);

  void unlinkNodes(SsaDef first, SsaDef last);

  SsaDef allocSsaDef();

  SsaDef lookupConstant(const Op& op) const;

};

}
